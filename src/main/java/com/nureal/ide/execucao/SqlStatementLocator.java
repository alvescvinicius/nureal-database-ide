package com.nureal.ide.execucao;

import java.util.List;

/**
 * Localiza os limites (offsets) da instrucao SQL que contem um determinado
 * ponto do texto — usado tanto pelo destacador de sintaxe (para saber quais
 * nomes de tabela/alias pertencem "a mesma instrucao" que a linha sendo
 * lexada) quanto pelo editor (para o destaque de fundo da instrucao atual,
 * ver secao 8.1 do pedido do usuario "Navegacao Inteligente e Interativa",
 * e para "selecionar/executar a instrucao sob o cursor" no duplo-clique e no
 * menu de contexto, ver {@code SqlEditorPane}).
 *
 * Consciente de strings ({@code '...'}, {@code "..."}), identificadores
 * entre crases ({@code `...`}) e comentarios ({@code --}, {@code #},
 * {@code /* ... * /}) — um {@code ;} dentro deles nunca conta como fim de
 * instrucao. Ponto UNICO desta logica: antes, uma variacao dela estava
 * duplicada em {@code SqlFoldParser}, {@code UnquotedDateGuard} e
 * {@code SqlHighlightTokenMaker}; esta classe nao os substitui (cada um tem
 * uma necessidade ligeiramente diferente — ranges completos vs. so limites),
 * mas qualquer NOVO uso de "onde comeca/termina a instrucao atual" deve vir
 * daqui.
 */
public final class SqlStatementLocator {

    private SqlStatementLocator() {
    }

    /**
     * Limites {@code [inicio, fim)} da instrucao que contem {@code offset}
     * dentro de {@code full}, ja aparados de espacos/quebras de linha nas
     * pontas.
     *
     * Um {@code offset} que cai no "vao" entre duas instrucoes (o ";" em si,
     * ou qualquer espaco/linha em branco DEPOIS dele e ANTES do primeiro
     * caractere de verdade da PROXIMA instrucao) pertence a instrucao
     * ANTERIOR, nunca a seguinte — mesmo criterio de qualquer editor SQL
     * (DBeaver, SSMS etc.): terminar de digitar uma instrucao e posicionar o
     * cursor logo apos o ";" continua "dentro" dela para efeitos de
     * selecionar/executar. Sem isto, um duplo-clique bem em cima do ";" ou
     * logo depois dele (posicao MUITO comum: e exatamente onde o cursor fica
     * apos terminar de digitar a instrucao) selecionava a instrucao de BAIXO
     * em vez da que o usuario estava olhando — bug relatado pelo usuario.
     */
    public static int[] boundsAt(String full, int offset) {
        return boundsAt(full, offset, SqlScriptRules.DEFAULT);
    }

    /** Igual a {@link #boundsAt(String, int)}, com as regras lexicas do banco da aba. */
    public static int[] boundsAt(String full, int offset, SqlScriptRules rules) {
        return boundsIn(full, SqlScriptScanner.segments(full, rules), offset);
    }

    /**
     * Mesma regra de {@link #boundsAt(String, int)}, mas sobre intervalos ja
     * calculados por {@link SqlScriptScanner#segments} — para quem guarda os
     * intervalos em cache e nao quer varrer o texto inteiro de novo a cada
     * movimento do cursor (ver {@code StatementIndex} no editor).
     */
    public static int[] boundsIn(String full, List<int[]> segments, int offset) {
        int n = full.length();
        int safeOffset = Math.max(0, Math.min(offset, n));
        for (int idx = 0; idx < segments.size(); idx++) {
            int[] trimmed = trim(full, segments.get(idx));
            boolean isLast = idx == segments.size() - 1;
            if (isLast) {
                return trimmed;
            }
            int nextTrimmedStart = trim(full, segments.get(idx + 1))[0];
            if (safeOffset < nextTrimmedStart) {
                return trimmed;
            }
        }
        return new int[] {0, 0};
    }

    /** Apara espacos/quebras de linha nas pontas de {@code [seg[0], seg[1])} — a instrucao de verdade, sem a "moldura" em branco ao redor. */
    static int[] trim(String full, int[] seg) {
        int start = seg[0];
        int end = seg[1];
        while (start < end && Character.isWhitespace(full.charAt(start))) {
            start++;
        }
        while (end > start && Character.isWhitespace(full.charAt(end - 1))) {
            end--;
        }
        return new int[] {start, end};
    }
}
