package com.nureal.ide.editor;

import com.nureal.ide.compartilhado.designsystem.Buttons;
import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.designsystem.ThemeManager;
import com.nureal.ide.compartilhado.designsystem.Typography;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultHighlighter;
import javax.swing.text.Highlighter;

import org.fife.ui.rsyntaxtextarea.DocumentRange;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

/**
 * Janela "Localizar / Substituir / Marcar" do editor SQL, no estilo do
 * Notepad++ (pedido do usuario): janela de verdade (com barra de titulo,
 * arrastavel e redimensionavel), que nasce CENTRALIZADA sobre a IDE e
 * continua aberta enquanto se edita — nao fecha sozinha ao perder o foco
 * como o popup anterior. Tres abas:
 * <ul>
 * <li><b>Localizar</b>: proximo/anterior (Enter/Shift+Enter, F3/Shift+F3 no
 * editor), contar e "Localizar todos" (lista com linha e trecho; clique vai
 * ate a ocorrencia);</li>
 * <li><b>Substituir</b>: substituir a ocorrencia atual ou todas, com
 * pre-visualizacao "antes -&gt; depois" ao vivo;</li>
 * <li><b>Marcar</b>: so DESTACA todas as ocorrencias no texto (sem mover o
 * cursor nem alterar nada) — as marcacoes ficam ate "Limpar marcacoes".</li>
 * </ul>
 * Opcoes compartilhadas: palavra inteira, maiusculas/minusculas, circular,
 * somente na selecao e modo Normal / Estendido / Expressao regular (com
 * ". corresponde a nova linha") — ver {@link TextSearch}.
 * <p>
 * Uma janela por janela-mae, compartilhada pelas abas de SQL: atua sempre no
 * editor que a abriu por ultimo ou que recebeu o foco depois (ver
 * {@link #retargetIfOpen}). Historicos de busca/substituicao valem para a
 * sessao inteira (em memoria).
 */
public final class FindReplaceDialog {

    private static final int MAX_HISTORY = 15;
    private static final int MAX_PREVIEW = 10;
    private static final int MAX_FIND_ALL = 2000;
    private static final int TAB_FIND = 0;
    private static final int TAB_REPLACE = 1;
    private static final int TAB_MARK = 2;
    /** Lista de marcacoes ("Marcar") guardada no proprio editor, para "Limpar" achar as dele. */
    private static final String MARKS_PROPERTY = "nureal.findMarks";

    private static final Map<Window, FindReplaceDialog> BY_WINDOW = new WeakHashMap<>();
    private static final List<String> FIND_HISTORY = new ArrayList<>();
    private static final List<String> REPLACE_HISTORY = new ArrayList<>();

    private final JDialog dialog;
    private RSyntaxTextArea target;
    private EditorUndoManager undo;

    private final JTabbedPane tabs = new JTabbedPane();
    private final JComboBox<String> findCombo = historyCombo();
    private final JComboBox<String> replaceCombo = historyCombo();
    private final JLabel replaceLabel = new JLabel("Substituir por:");
    private final JCheckBox wholeWord = new JCheckBox("Palavra inteira");
    private final JCheckBox matchCase = new JCheckBox("Diferenciar maiúsculas/minúsculas");
    private final JCheckBox wrap = new JCheckBox("Circular (volta ao início)", true);
    private final JCheckBox inSelection = new JCheckBox("Somente na seleção");
    private final JRadioButton modeNormal = new JRadioButton("Normal", true);
    private final JRadioButton modeExtended = new JRadioButton("Estendido (\\n, \\r, \\t, \\0, \\x...)");
    private final JRadioButton modeRegex = new JRadioButton("Expressão regular");
    private final JCheckBox dotAll = new JCheckBox(". corresponde a nova linha");
    private final JLabel status = new JLabel(" ");
    private final CardLayout buttonCards = new CardLayout();
    private final JPanel buttons = new JPanel(buttonCards);
    private final CardLayout bottomCards = new CardLayout();
    private final JPanel bottom = new JPanel(bottomCards);
    private final JTextArea preview = new JTextArea(6, 50);
    private final DefaultListModel<Hit> hitsModel = new DefaultListModel<>();
    private final JList<Hit> hitsList = new JList<>(hitsModel);
    private final Timer liveUpdate = new Timer(150, e -> refreshLive());
    /** Posicao de uma ocorrencia VAZIA ja visitada (ex.: "^"), para o proximo "Localizar" nao ficar parado nela. */
    private int lastEmptyMatchAt = -1;

    /** Linha da lista "Localizar todos". */
    private record Hit(int start, int end, int line, int column, String text) {
        @Override
        public String toString() {
            return "Linha " + line + ", col " + column + ":  " + text.strip();
        }
    }

    // ---------- Entrada ----------

    /**
     * Abre (ou traz para a frente) a janela da janela-mae de {@code area},
     * apontada para esse editor. Com selecao de uma linha, ela vira o texto
     * a localizar; com selecao de varias linhas, liga "Somente na selecao".
     *
     * @param tab {@code 0} Localizar, {@code 1} Substituir, {@code 2} Marcar
     */
    static void open(RSyntaxTextArea area, EditorUndoManager undo, int tab) {
        Window owner = SwingUtilities.getWindowAncestor(area);
        FindReplaceDialog d = BY_WINDOW.computeIfAbsent(owner, FindReplaceDialog::new);
        d.show(area, undo, tab);
    }

    /** Fecha se estiver aberta para {@code area}; senao abre na aba Localizar (botao de busca da barra). */
    static void toggle(RSyntaxTextArea area, EditorUndoManager undo) {
        FindReplaceDialog d = BY_WINDOW.get(SwingUtilities.getWindowAncestor(area));
        if (d != null && d.dialog.isShowing() && d.target == area) {
            d.close();
        } else {
            open(area, undo, TAB_FIND);
        }
    }

    /** Editor que recebeu o foco passa a ser o alvo da janela, se ela estiver aberta (troca de aba de SQL). */
    static void retargetIfOpen(RSyntaxTextArea area, EditorUndoManager undo) {
        FindReplaceDialog d = BY_WINDOW.get(SwingUtilities.getWindowAncestor(area));
        if (d != null && d.dialog.isShowing() && d.target != area) {
            d.setTarget(area, undo);
            d.liveUpdate.restart();
        }
    }

    /** F3 / Shift+F3 no editor: repete a ultima busca sem abrir a janela (abre se ainda nao houver busca). */
    static void repeat(RSyntaxTextArea area, EditorUndoManager undo, boolean forward) {
        FindReplaceDialog d = BY_WINDOW.get(SwingUtilities.getWindowAncestor(area));
        if (d == null || d.findText().isEmpty()) {
            open(area, undo, TAB_FIND);
            return;
        }
        d.setTarget(area, undo);
        if (forward) {
            d.findNext();
        } else {
            d.findPrevious();
        }
    }

    /**
     * Remove do editor o destaque ao vivo e as marcacoes da aba "Marcar" —
     * usado antes de trocar o texto inteiro (ex.: formatar), cujos offsets
     * antigos deixariam marcas em lugares errados.
     */
    static void clearHighlights(RSyntaxTextArea area) {
        area.clearMarkAllHighlights();
        Object tags = area.getClientProperty(MARKS_PROPERTY);
        if (tags instanceof List<?> list) {
            for (Object tag : list) {
                area.getHighlighter().removeHighlight(tag);
            }
        }
        area.putClientProperty(MARKS_PROPERTY, null);
        area.repaint();
    }

    // ---------- Montagem ----------

    private FindReplaceDialog(Window owner) {
        dialog = new JDialog(owner, "Localizar e substituir", java.awt.Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                close();
            }
        });

        // As abas so escolhem o MODO: o conteudo (campos, opcoes, botoes) e
        // um so, logo abaixo — por isso as paginas das abas sao vazias e sem
        // altura.
        tabs.addTab("Localizar", emptyPage());
        tabs.addTab("Substituir", emptyPage());
        tabs.addTab("Marcar", emptyPage());
        tabs.setToolTipTextAt(TAB_MARK, "Só destaca as ocorrências no texto, sem mover o cursor");
        tabs.addChangeListener(e -> onTabChanged());

        JPanel content = new JPanel(new BorderLayout(0, 6));
        content.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));
        content.add(buildFields(), BorderLayout.NORTH);
        content.add(buildOptions(), BorderLayout.CENTER);
        content.add(buildBottom(), BorderLayout.SOUTH);

        JPanel root = new JPanel(new BorderLayout());
        root.add(tabs, BorderLayout.NORTH);
        root.add(content, BorderLayout.CENTER);
        root.add(buildButtons(), BorderLayout.EAST);
        dialog.setContentPane(root);

        bindDialogKeys(root);
        liveUpdate.setRepeats(false);
        DocumentListener changed = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                liveUpdate.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                liveUpdate.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                liveUpdate.restart();
            }
        };
        editorOf(findCombo).getDocument().addDocumentListener(changed);
        editorOf(replaceCombo).getDocument().addDocumentListener(changed);
        for (javax.swing.AbstractButton b : new javax.swing.AbstractButton[] { wholeWord, matchCase, inSelection,
                modeNormal, modeExtended, modeRegex, dotAll }) {
            b.addActionListener(e -> {
                dotAll.setEnabled(modeRegex.isSelected());
                liveUpdate.restart();
            });
        }
        dotAll.setEnabled(false);

        onTabChanged();
        dialog.pack();
        dialog.setMinimumSize(new Dimension(620, dialog.getPreferredSize().height));
        // Nasce centralizada sobre a IDE (pedido do usuario); depois fica
        // onde o usuario deixar — a mesma janela e reaproveitada.
        dialog.setLocationRelativeTo(owner);
    }

    private JPanel buildFields() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 0, 2, 8);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;
        c.gridy = 0;
        p.add(new JLabel("Localizar:"), c);
        c.gridy = 1;
        p.add(replaceLabel, c);
        c.gridx = 1;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(2, 0, 2, 0);
        p.add(findCombo, c);
        c.gridy = 1;
        p.add(replaceCombo, c);
        editorOf(findCombo).putClientProperty("JTextField.placeholderText", "texto ou expressão a localizar");
        editorOf(replaceCombo).putClientProperty("JTextField.placeholderText",
                "texto novo (regex: $1 ou \\1 para grupos)");
        bindKey(editorOf(findCombo), "ENTER", () -> {
            if (!hidePopup(findCombo)) {
                primaryAction();
            }
        });
        bindKey(editorOf(findCombo), "shift ENTER", this::findPrevious);
        bindKey(editorOf(replaceCombo), "ENTER", () -> {
            if (!hidePopup(replaceCombo)) {
                replaceOne();
            }
        });
        return p;
    }

    private JPanel buildOptions() {
        for (JComponent b : new JComponent[] { wholeWord, matchCase, wrap, inSelection, modeNormal, modeExtended,
                modeRegex, dotAll }) {
            b.setOpaque(false);
        }
        inSelection.setToolTipText("Vale para Contar, Localizar todos, Marcar todos e Substituir tudo");
        wrap.setToolTipText("Ao chegar no fim (ou no início), continua do outro lado");
        dotAll.setToolTipText("No modo expressão regular, o \".\" também casa a quebra de linha");
        modeExtended.setToolTipText("Aceita \\n, \\r, \\t, \\0, \\\\, \\xHH e \\uHHHH no texto a localizar e no substituto");
        modeRegex.setToolTipText("Expressão regular do Java: ^ e $ valem por linha; grupos no substituto com $1 ou \\1");
        ButtonGroup modes = new ButtonGroup();
        modes.add(modeNormal);
        modes.add(modeExtended);
        modes.add(modeRegex);

        JPanel checks = new JPanel(new GridLayout(2, 2, 12, 0));
        checks.add(wholeWord);
        checks.add(matchCase);
        checks.add(wrap);
        checks.add(inSelection);

        JPanel modePanel = new JPanel(new GridLayout(2, 2, 12, 0));
        modePanel.setBorder(BorderFactory.createTitledBorder("Modo de busca"));
        modePanel.add(modeNormal);
        modePanel.add(modeExtended);
        modePanel.add(modeRegex);
        modePanel.add(dotAll);

        Typography.tertiary(status);
        JPanel p = new JPanel(new BorderLayout(0, 6));
        p.add(checks, BorderLayout.NORTH);
        p.add(modePanel, BorderLayout.CENTER);
        p.add(status, BorderLayout.SOUTH);
        return p;
    }

    private JComponent buildButtons() {
        buttons.add(column(
                button("Localizar próximo", "Enter / F3", this::findNext),
                button("Localizar anterior", "Shift+Enter / Shift+F3", this::findPrevious),
                button("Contar", null, this::count),
                button("Localizar todos", "Lista todas as ocorrências com a linha", this::findAll)), "find");
        buttons.add(column(
                button("Localizar próximo", "F3", this::findNext),
                button("Substituir", "Substitui a ocorrência selecionada e vai para a próxima (Enter)",
                        this::replaceOne),
                button("Substituir tudo", null, this::replaceAll)), "replace");
        buttons.add(column(
                button("Marcar todos", "Destaca todas as ocorrências (Enter)", this::markAll),
                button("Limpar marcações", null, this::clearMarks)), "mark");
        JButton close = button("Fechar", "Esc", this::close);
        JPanel side = new JPanel(new BorderLayout());
        side.setBorder(BorderFactory.createEmptyBorder(40, 0, 10, 10));
        side.add(buttons, BorderLayout.NORTH);
        side.add(close, BorderLayout.SOUTH);
        return side;
    }

    private JPanel buildBottom() {
        preview.setEditable(false);
        preview.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN,
                preview.getFont().getSize()));
        JScrollPane previewScroll = new JScrollPane(preview);
        previewScroll.setBorder(BorderFactory.createTitledBorder("Pré-visualização (antes → depois)"));

        hitsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        hitsList.setVisibleRowCount(7);
        hitsList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                goToSelectedHit();
            }
        });
        bindKey(hitsList, "ENTER", this::goToSelectedHit);
        JScrollPane hitsScroll = new JScrollPane(hitsList);
        hitsScroll.setBorder(BorderFactory.createTitledBorder("Ocorrências (clique para ir)"));

        bottom.add(new JPanel(), "none");
        bottom.add(previewScroll, "preview");
        bottom.add(hitsScroll, "hits");
        return bottom;
    }

    private static JPanel emptyPage() {
        JPanel p = new JPanel();
        p.setPreferredSize(new Dimension(0, 0));
        return p;
    }

    private static JPanel column(JButton... bs) {
        JPanel p = new JPanel(new GridLayout(0, 1, 0, 6));
        for (JButton b : bs) {
            p.add(b);
        }
        return p;
    }

    private static JButton button(String text, String tip, Runnable action) {
        JButton b = new JButton(text);
        b.setToolTipText(tip);
        b.addActionListener(e -> action.run());
        Buttons.styleSecondary(b);
        return b;
    }

    private static JComboBox<String> historyCombo() {
        JComboBox<String> c = new JComboBox<>();
        c.setEditable(true);
        c.setPrototypeDisplayValue("SELECT * FROM tabela WHERE coluna = 'valor'");
        return c;
    }

    private static JTextField editorOf(JComboBox<String> c) {
        return (JTextField) c.getEditor().getEditorComponent();
    }

    private static boolean hidePopup(JComboBox<String> c) {
        if (c.isPopupVisible()) {
            c.setPopupVisible(false);
            return true;
        }
        return false;
    }

    private void bindDialogKeys(JComponent root) {
        bindKey(root, JComponent.WHEN_IN_FOCUSED_WINDOW, "ESCAPE", () -> {
            if (!hidePopup(findCombo) && !hidePopup(replaceCombo)) {
                close();
            }
        });
        bindKey(root, JComponent.WHEN_IN_FOCUSED_WINDOW, "control F", () -> selectTab(TAB_FIND));
        bindKey(root, JComponent.WHEN_IN_FOCUSED_WINDOW, "control H", () -> selectTab(TAB_REPLACE));
        bindKey(root, JComponent.WHEN_IN_FOCUSED_WINDOW, "control M", () -> selectTab(TAB_MARK));
        bindKey(root, JComponent.WHEN_IN_FOCUSED_WINDOW, "F3", this::findNext);
        bindKey(root, JComponent.WHEN_IN_FOCUSED_WINDOW, "shift F3", this::findPrevious);
    }

    private static void bindKey(JComponent c, String key, Runnable r) {
        bindKey(c, JComponent.WHEN_FOCUSED, key, r);
    }

    private static void bindKey(JComponent c, int condition, String key, Runnable r) {
        String id = "nureal.find." + key;
        c.getInputMap(condition).put(KeyStroke.getKeyStroke(key), id);
        c.getActionMap().put(id, new AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                r.run();
            }
        });
    }

    // ---------- Ciclo de vida ----------

    private void show(RSyntaxTextArea area, EditorUndoManager undoManager, int tab) {
        setTarget(area, undoManager);
        String sel = area.getSelectedText();
        if (sel != null && !sel.isEmpty()) {
            if (sel.contains("\n")) {
                inSelection.setSelected(true);
            } else {
                inSelection.setSelected(false);
                editorOf(findCombo).setText(sel);
            }
        }
        selectTab(tab);
        if (!dialog.isShowing()) {
            dialog.setVisible(true);
        }
        dialog.toFront();
        liveUpdate.restart();
    }

    private void selectTab(int tab) {
        tabs.setSelectedIndex(tab);
        JTextField f = editorOf(tab == TAB_REPLACE && !findText().isEmpty() ? replaceCombo : findCombo);
        SwingUtilities.invokeLater(() -> {
            f.requestFocusInWindow();
            f.selectAll();
        });
    }

    private void onTabChanged() {
        int tab = tabs.getSelectedIndex();
        boolean replace = tab == TAB_REPLACE;
        replaceLabel.setVisible(replace);
        replaceCombo.setVisible(replace);
        buttonCards.show(buttons, tab == TAB_FIND ? "find" : replace ? "replace" : "mark");
        bottomCards.show(bottom, replace ? "preview" : (tab == TAB_FIND && !hitsModel.isEmpty()) ? "hits" : "none");
        dialog.setTitle(switch (tab) {
            case TAB_REPLACE -> "Substituir";
            case TAB_MARK -> "Marcar (só destacar)";
            default -> "Localizar";
        });
        refit();
        liveUpdate.restart();
    }

    /** Recalcula a altura (a area de baixo aparece/some conforme a aba) sem encolher a largura escolhida. */
    private void refit() {
        if (!dialog.isDisplayable()) {
            return;
        }
        Dimension pref = dialog.getPreferredSize();
        dialog.setSize(Math.max(dialog.getWidth(), pref.width), pref.height);
    }

    private void setTarget(RSyntaxTextArea area, EditorUndoManager undoManager) {
        if (target != null && target != area) {
            target.clearMarkAllHighlights();
        }
        target = area;
        undo = undoManager;
        lastEmptyMatchAt = -1;
    }

    private void close() {
        liveUpdate.stop();
        dialog.setVisible(false);
        if (target != null) {
            target.clearMarkAllHighlights(); // destaque "ao vivo"; as marcacoes da aba Marcar ficam
            target.requestFocusInWindow();
        }
    }

    // ---------- Opcoes ----------

    private String findText() {
        return editorOf(findCombo).getText();
    }

    private String replaceText() {
        return editorOf(replaceCombo).getText();
    }

    private TextSearch.Options options() {
        TextSearch.Mode mode = modeRegex.isSelected() ? TextSearch.Mode.REGEX
                : modeExtended.isSelected() ? TextSearch.Mode.EXTENDED : TextSearch.Mode.NORMAL;
        return new TextSearch.Options(findText(), matchCase.isSelected(), wholeWord.isSelected(), mode,
                dotAll.isSelected());
    }

    /** Padrao compilado, ou {@code null} (e o motivo no status) se vazio/invalido. */
    private Pattern pattern() {
        if (target == null || findText().isEmpty()) {
            setStatus("Digite o que localizar.", false);
            return null;
        }
        try {
            return TextSearch.compile(options());
        } catch (PatternSyntaxException ex) {
            setStatus("Expressão regular inválida: " + ex.getDescription(), true);
            return null;
        }
    }

    private void setStatus(String text, boolean error) {
        status.setText(text);
        status.setForeground(error ? GridTheme.ACCENT_ERROR : GridTheme.MUTED_TEXT);
    }

    private String text() {
        return target.getText();
    }

    /** Trecho onde contar/marcar/listar/substituir tudo: a selecao (se marcado e houver) ou o texto inteiro. */
    private int[] scope() {
        int len = target.getDocument().getLength();
        if (inSelection.isSelected() && target.getSelectionStart() != target.getSelectionEnd()) {
            return new int[] { target.getSelectionStart(), target.getSelectionEnd() };
        }
        return new int[] { 0, len };
    }

    private static void remember(List<String> history, JComboBox<String> combo, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        history.remove(value);
        history.add(0, value);
        while (history.size() > MAX_HISTORY) {
            history.remove(history.size() - 1);
        }
        JTextField editor = editorOf(combo);
        int caret = editor.getCaretPosition();
        combo.removeAllItems();
        for (String h : history) {
            combo.addItem(h);
        }
        editor.setText(value);
        editor.setCaretPosition(Math.min(caret, value.length()));
    }

    private void rememberAll() {
        remember(FIND_HISTORY, findCombo, findText());
        if (tabs.getSelectedIndex() == TAB_REPLACE) {
            remember(REPLACE_HISTORY, replaceCombo, replaceText());
        }
    }

    // ---------- Acoes ----------

    private void primaryAction() {
        switch (tabs.getSelectedIndex()) {
            case TAB_MARK -> markAll();
            default -> findNext();
        }
    }

    private void findNext() {
        Pattern p = pattern();
        if (p == null) {
            return;
        }
        rememberAll();
        String t = text();
        int from = target.getSelectionEnd();
        if (target.getSelectionStart() == from && from == lastEmptyMatchAt) {
            from++; // ocorrencia vazia (ex.: "^") ja visitada: anda 1
        }
        TextSearch.Match m = TextSearch.findNext(p, t, from, wrap.isSelected());
        select(p, t, m, true);
    }

    private void findPrevious() {
        Pattern p = pattern();
        if (p == null) {
            return;
        }
        rememberAll();
        String t = text();
        TextSearch.Match m = TextSearch.findPrevious(p, t, target.getSelectionStart(), wrap.isSelected());
        select(p, t, m, false);
    }

    private void select(Pattern p, String t, TextSearch.Match m, boolean forward) {
        if (m == null) {
            setStatus(forward ? "Nenhuma ocorrência daqui até o fim." : "Nenhuma ocorrência daqui até o início.",
                    false);
            markLive(p, t);
            return;
        }
        lastEmptyMatchAt = m.empty() ? m.start() : -1;
        target.select(m.start(), m.end());
        scrollTo(m.start());
        List<TextSearch.Match> all = markLive(p, t);
        int index = all.indexOf(m) + 1;
        setStatus(index > 0 ? index + " / " + all.size() + plural(all.size()) : all.size() + plural(all.size()),
                false);
    }

    private void count() {
        Pattern p = pattern();
        if (p == null) {
            return;
        }
        rememberAll();
        int[] s = scope();
        int n = TextSearch.findAll(p, text(), s[0], s[1]).size();
        setStatus("Contagem: " + n + plural(n) + (s[1] - s[0] < target.getDocument().getLength() ? " na seleção" : ""),
                false);
    }

    private void findAll() {
        Pattern p = pattern();
        if (p == null) {
            return;
        }
        rememberAll();
        String t = text();
        int[] s = scope();
        List<TextSearch.Match> all = TextSearch.findAll(p, t, s[0], s[1]);
        hitsModel.clear();
        for (TextSearch.Match m : all.subList(0, Math.min(all.size(), MAX_FIND_ALL))) {
            int column = m.start() - (t.lastIndexOf('\n', m.start() - 1) + 1) + 1;
            hitsModel.addElement(new Hit(m.start(), m.end(), TextSearch.lineOf(t, m.start()), column,
                    TextSearch.lineTextAt(t, m.start())));
        }
        setStatus(all.size() + plural(all.size())
                + (all.size() > MAX_FIND_ALL ? " (mostrando as " + MAX_FIND_ALL + " primeiras)" : ""), false);
        bottomCards.show(bottom, "hits");
        refit();
        markLive(p, t);
    }

    private void goToSelectedHit() {
        Hit h = hitsList.getSelectedValue();
        if (h == null || target == null) {
            return;
        }
        int len = target.getDocument().getLength();
        target.select(Math.min(h.start(), len), Math.min(h.end(), len));
        scrollTo(h.start());
    }

    private void replaceOne() {
        Pattern p = pattern();
        if (p == null) {
            return;
        }
        rememberAll();
        String t = text();
        int a = target.getSelectionStart();
        int b = target.getSelectionEnd();
        String repl = TextSearch.replacementAt(p, t, a, b, replaceText(), options());
        if (repl != null) {
            undo.runAsSingleEdit(() -> target.replaceRange(repl, a, b));
            target.setCaretPosition(a + repl.length());
        }
        findNext();
        if (repl != null) {
            setStatus("1 substituição feita. " + status.getText(), false);
        }
    }

    private void replaceAll() {
        Pattern p = pattern();
        if (p == null) {
            return;
        }
        rememberAll();
        String t = text();
        int[] s = scope();
        boolean selection = s[1] - s[0] < t.length();
        TextSearch.ReplaceAllResult r = TextSearch.replaceAll(p, t, s[0], s[1], replaceText(), options());
        if (r.count() > 0) {
            undo.runAsSingleEdit(() -> target.replaceRange(r.text(), s[0], s[1]));
            if (selection) {
                target.select(s[0], s[0] + r.text().length()); // continua "na selecao" para repetir
            }
        }
        setStatus(r.count() + (r.count() == 1 ? " substituição" : " substituições") + (selection ? " na seleção." : "."),
                false);
        liveUpdate.restart();
    }

    /** "Marcar todos": destaque persistente (nao mexe no cursor nem no texto) ate "Limpar marcacoes". */
    private void markAll() {
        Pattern p = pattern();
        if (p == null) {
            return;
        }
        rememberAll();
        clearMarks();
        int[] s = scope();
        List<TextSearch.Match> all = TextSearch.findAll(p, text(), s[0], s[1]);
        Highlighter h = target.getHighlighter();
        Highlighter.HighlightPainter painter = new DefaultHighlighter.DefaultHighlightPainter(markColor());
        List<Object> tags = new ArrayList<>();
        for (TextSearch.Match m : all) {
            if (m.empty()) {
                continue;
            }
            try {
                tags.add(h.addHighlight(m.start(), m.end(), painter));
            } catch (BadLocationException ignored) {
                // texto mudou entre a busca e o destaque: ignora essa ocorrencia
            }
        }
        target.putClientProperty(MARKS_PROPERTY, tags);
        target.repaint();
        setStatus(tags.size() + (tags.size() == 1 ? " ocorrência marcada." : " ocorrências marcadas."), false);
    }

    private void clearMarks() {
        if (target == null) {
            return;
        }
        Object tags = target.getClientProperty(MARKS_PROPERTY);
        if (tags instanceof List<?> list) {
            for (Object tag : list) {
                target.getHighlighter().removeHighlight(tag);
            }
        }
        target.putClientProperty(MARKS_PROPERTY, null);
        target.repaint();
        if (tabs.getSelectedIndex() == TAB_MARK) {
            setStatus("Marcações limpas.", false);
        }
    }

    /** Amarelo/ambar translucido — visivel nos temas claros e escuros sem esconder a sintaxe. */
    private static Color markColor() {
        return ThemeManager.current().dark() ? new Color(255, 196, 0, 70) : new Color(230, 170, 0, 85);
    }

    // ---------- Ao vivo: destaque, contagem e pre-visualizacao ----------

    private void refreshLive() {
        if (target == null || !dialog.isShowing()) {
            return;
        }
        if (findText().isEmpty()) {
            target.clearMarkAllHighlights();
            preview.setText("");
            setStatus(" ", false);
            return;
        }
        Pattern p;
        try {
            p = TextSearch.compile(options());
        } catch (PatternSyntaxException ex) {
            target.clearMarkAllHighlights();
            setStatus("Expressão regular inválida: " + ex.getDescription(), true);
            preview.setText("");
            return;
        }
        String t = text();
        if (tabs.getSelectedIndex() == TAB_MARK) {
            target.clearMarkAllHighlights();
            int[] s = scope();
            int n = TextSearch.findAll(p, t, s[0], s[1]).size();
            setStatus(n + plural(n) + " — clique em \"Marcar todos\" para destacar.", false);
            return;
        }
        List<TextSearch.Match> all = markLive(p, t);
        setStatus(all.size() + plural(all.size()), false);
        if (tabs.getSelectedIndex() == TAB_REPLACE) {
            updatePreview(p, t);
        }
    }

    /** Destaque leve de todas as ocorrencias enquanto a janela esta aberta (some ao fechar). */
    private List<TextSearch.Match> markLive(Pattern p, String t) {
        List<TextSearch.Match> all = TextSearch.findAll(p, t, 0, t.length());
        List<DocumentRange> ranges = new ArrayList<>();
        for (TextSearch.Match m : all) {
            if (!m.empty()) {
                ranges.add(new DocumentRange(m.start(), m.end()));
            }
        }
        target.markAll(ranges);
        return all;
    }

    private void updatePreview(Pattern p, String t) {
        int[] s = scope();
        List<TextSearch.Match> all = TextSearch.findAll(p, t, s[0], s[1]);
        if (all.isEmpty()) {
            preview.setText("Nenhuma ocorrência.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        TextSearch.Options o = options();
        for (TextSearch.Match m : all.subList(0, Math.min(all.size(), MAX_PREVIEW))) {
            // Linha(s) inteira(s) em volta da ocorrencia (em regex/estendido ela
            // pode atravessar quebras de linha, mostradas como "⏎").
            int lineStart = t.lastIndexOf('\n', m.start() - 1) + 1;
            int lineEnd = t.indexOf('\n', m.end());
            if (lineEnd < 0) {
                lineEnd = t.length();
            }
            String repl = TextSearch.replacementAt(p, t, m.start(), m.end(), replaceText(), o);
            String before = t.substring(lineStart, lineEnd);
            String after = t.substring(lineStart, m.start()) + (repl == null ? "" : repl) + t.substring(m.end(), lineEnd);
            sb.append(TextSearch.lineOf(t, m.start())).append(": ").append(before.replace("\n", "⏎").strip()).append('\n');
            sb.append("   → ").append(after.replace("\n", "⏎").strip()).append('\n');
        }
        if (all.size() > MAX_PREVIEW) {
            sb.append("\n… e mais ").append(all.size() - MAX_PREVIEW).append(plural(all.size() - MAX_PREVIEW));
        }
        preview.setText(sb.toString());
        preview.setCaretPosition(0);
    }

    private void scrollTo(int offset) {
        try {
            java.awt.geom.Rectangle2D r = target.modelToView2D(offset);
            if (r != null) {
                target.scrollRectToVisible(r.getBounds());
            }
        } catch (BadLocationException ignored) {
            // offset fora do documento: nada a rolar
        }
    }

    private static String plural(int n) {
        return n == 1 ? " ocorrência" : " ocorrências";
    }
}
