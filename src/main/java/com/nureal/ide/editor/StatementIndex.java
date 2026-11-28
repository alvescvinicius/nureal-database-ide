package com.nureal.ide.editor;

import java.util.List;
import java.util.function.Supplier;

import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;

import com.nureal.ide.execucao.SqlScriptRules;
import com.nureal.ide.execucao.SqlScriptScanner;
import com.nureal.ide.execucao.SqlStatementLocator;

/**
 * Texto e limites de instrucao de UM editor, calculados uma vez por versao
 * do documento e compartilhados por todos que precisam deles a cada tecla ou
 * movimento do cursor (destaque da instrucao atual, destaque de referencias,
 * breadcrumb, negrito de alias no {@link SqlHighlightTokenMaker}).
 *
 * <p>Antes, cada um desses chamava {@code getText()} (copia do documento
 * inteiro) e varria o script do inicio — quatro ou mais varreduras completas
 * por tecla, e uma por instrucao ao abrir um arquivo grande. Agora a
 * varredura acontece uma vez por edicao.
 *
 * <p>So para a EDT (como o proprio documento Swing).
 */
public final class StatementIndex implements DocumentListener {

    private static final String CLIENT_KEY = StatementIndex.class.getName();

    /** De onde vem as regras do banco ativo (DELIMITER, $$, #) — definido uma vez pela janela principal. */
    private static volatile Supplier<SqlScriptRules> rulesSource = () -> SqlScriptRules.DEFAULT;

    private final Document document;
    private String text;
    private List<int[]> segments;
    private SqlScriptRules rulesUsed;

    private StatementIndex(Document document) {
        this.document = document;
        document.addDocumentListener(this);
    }

    /** Indice do editor {@code area}, criado no primeiro uso e guardado no proprio componente. */
    static StatementIndex of(JTextComponent area) {
        Object existing = area.getClientProperty(CLIENT_KEY);
        if (existing instanceof StatementIndex idx && idx.document == area.getDocument()) {
            return idx;
        }
        StatementIndex idx = new StatementIndex(area.getDocument());
        area.putClientProperty(CLIENT_KEY, idx);
        return idx;
    }

    public static void setRulesSource(Supplier<SqlScriptRules> source) {
        rulesSource = (source != null) ? source : () -> SqlScriptRules.DEFAULT;
    }

    /** Texto atual do documento (mesma String enquanto ele nao mudar). */
    String text() {
        ensureFresh();
        return text;
    }

    /** Limites aparados da instrucao que contem {@code offset} — mesma regra de {@link SqlStatementLocator#boundsAt}. */
    int[] boundsAt(int offset) {
        ensureFresh();
        return SqlStatementLocator.boundsIn(text, segments, offset);
    }

    private void ensureFresh() {
        SqlScriptRules rules = rulesSource.get();
        // O tamanho tambem e conferido: o TokenMaker e chamado DURANTE a
        // edicao, antes de os DocumentListeners (este incluido) serem avisados.
        if (text != null && rules == rulesUsed && text.length() == document.getLength()) {
            return;
        }
        try {
            text = document.getText(0, document.getLength());
        } catch (BadLocationException ex) {
            text = "";
        }
        rulesUsed = rules;
        segments = SqlScriptScanner.segments(text, rules);
    }

    private void invalidate() {
        text = null;
        segments = null;
    }

    @Override
    public void insertUpdate(DocumentEvent e) {
        invalidate();
    }

    @Override
    public void removeUpdate(DocumentEvent e) {
        invalidate();
    }

    @Override
    public void changedUpdate(DocumentEvent e) {
        // so atributos de estilo: o texto nao mudou
    }
}
