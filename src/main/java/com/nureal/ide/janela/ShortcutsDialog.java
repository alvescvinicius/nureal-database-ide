package com.nureal.ide.janela;

import com.nureal.ide.compartilhado.designsystem.Buttons;
import com.nureal.ide.compartilhado.designsystem.dialog.DialogShell;
import com.nureal.ide.compartilhado.ui.Avisos;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Tela "Atalhos de teclado": lista todas as acoes do {@link AppActions} com o
 * atalho atual e deixa trocar, remover ou voltar ao padrao os atalhos das
 * acoes personalizaveis. As mudancas so valem ao clicar em "Salvar" — ai
 * {@code onSave} religa os atalhos na janela e grava o arquivo (ver
 * {@link ShortcutPreferences}). Acoes de atalho fixo (tratado pelo editor
 * SQL) aparecem na lista, mas nao podem ser alteradas.
 */
final class ShortcutsDialog {

    private final AppActions actions;
    private final Runnable onSave;
    private final JDialog dialog;
    /** Atalho em edicao por acao (so personalizaveis) — so aplicado no "Salvar". */
    private final Map<AppActions.AppAction, KeyStroke> pending = new LinkedHashMap<>();
    private final List<AppActions.AppAction> all;
    private final List<AppActions.AppAction> visible = new ArrayList<>();
    private final Model model = new Model();
    private final JTable table = new JTable(model);

    private ShortcutsDialog(Window owner, AppActions actions, Runnable onSave) {
        this.actions = actions;
        this.onSave = onSave;
        this.all = new ArrayList<>(actions.all());
        for (AppActions.AppAction a : all) {
            if (a.customizable()) {
                pending.put(a, a.accelerator());
            }
        }
        DialogShell shell = DialogShell.create(owner, "Atalhos de teclado", JDialog.ModalityType.APPLICATION_MODAL);
        this.dialog = shell.dialog();
        shell.north(buildSearchBar()).center(buildTable()).south(buildFooter());
        filter("");
        shell.show(720, 560);
    }

    /** Abre a tela (modal); {@code onSave} roda depois de aplicar os atalhos novos nas acoes. */
    static void open(Component parent, AppActions actions, Runnable onSave) {
        Window owner = (parent instanceof Window w) ? w : javax.swing.SwingUtilities.getWindowAncestor(parent);
        new ShortcutsDialog(owner, actions, onSave);
    }

    // ---------- Montagem ----------

    private JPanel buildSearchBar() {
        JTextField search = new JTextField();
        search.putClientProperty("JTextField.placeholderText", "Buscar ação ou atalho...");
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filter(search.getText());
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filter(search.getText());
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filter(search.getText());
            }
        });
        JLabel hint = new JLabel("<html>Clique duas vezes numa ação para trocar o atalho. Ações marcadas como "
                + "<i>fixo</i> são tratadas pelo editor SQL e não podem ser alteradas.</html>");
        hint.setForeground(UIManager.getColor("Label.disabledForeground"));
        JPanel bar = new JPanel(new BorderLayout(0, 6));
        bar.setBorder(BorderFactory.createEmptyBorder(10, 10, 6, 10));
        bar.add(search, BorderLayout.NORTH);
        bar.add(hint, BorderLayout.CENTER);
        return bar;
    }

    private JScrollPane buildTable() {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(24);
        table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(110);
        table.getColumnModel().getColumn(1).setPreferredWidth(380);
        table.getColumnModel().getColumn(2).setPreferredWidth(170);
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focus,
                    int row, int column) {
                Component c = super.getTableCellRendererComponent(t, value, selected, focus, row, column);
                AppActions.AppAction a = visible.get(row);
                if (!selected) {
                    c.setForeground(a.customizable() ? t.getForeground()
                            : UIManager.getColor("Label.disabledForeground"));
                }
                return c;
            }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && table.rowAtPoint(e.getPoint()) >= 0) {
                    editSelected();
                }
            }
        });
        table.getInputMap(JTable.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "nureal.editShortcut");
        table.getActionMap().put("nureal.editShortcut", new javax.swing.AbstractAction() {
            private static final long serialVersionUID = 1L;

            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                editSelected();
            }
        });
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
        return scroll;
    }

    private JPanel buildFooter() {
        JButton change = new JButton("Alterar atalho...");
        change.addActionListener(e -> editSelected());
        JButton remove = new JButton("Remover atalho");
        remove.addActionListener(e -> {
            AppActions.AppAction a = selectedCustomizable();
            if (a != null) {
                pending.put(a, null);
                model.fireTableDataChanged();
            }
        });
        JButton restore = new JButton("Restaurar padrão");
        restore.addActionListener(e -> {
            AppActions.AppAction a = selectedCustomizable();
            if (a != null) {
                assign(a, a.defaultAccelerator());
            }
        });
        JButton restoreAll = new JButton("Restaurar todos");
        restoreAll.addActionListener(e -> {
            for (AppActions.AppAction a : pending.keySet()) {
                pending.put(a, a.defaultAccelerator());
            }
            model.fireTableDataChanged();
        });
        for (JButton b : new JButton[] { change, remove, restore, restoreAll }) {
            Buttons.styleSecondary(b);
        }
        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 8));
        left.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));
        left.add(change);
        left.add(remove);
        left.add(restore);
        left.add(restoreAll);

        JButton save = new JButton("Salvar");
        save.addActionListener(e -> save());

        JPanel footer = new JPanel(new BorderLayout());
        footer.add(left, BorderLayout.WEST);
        footer.add(Buttons.dialogFooter(dialog, save), BorderLayout.EAST);
        return footer;
    }

    // ---------- Comportamento ----------

    private void filter(String query) {
        String q = normalize(query);
        visible.clear();
        for (AppActions.AppAction a : all) {
            String haystack = normalize(a.category() + " " + a.name() + " " + AppActions.describe(shortcutOf(a)));
            if (q.isEmpty() || haystack.contains(q)) {
                visible.add(a);
            }
        }
        model.fireTableDataChanged();
    }

    private static String normalize(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT).trim();
    }

    private KeyStroke shortcutOf(AppActions.AppAction a) {
        return a.customizable() ? pending.get(a) : a.accelerator();
    }

    private AppActions.AppAction selectedCustomizable() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return null;
        }
        AppActions.AppAction a = visible.get(table.convertRowIndexToModel(row));
        if (!a.customizable()) {
            Avisos.mensagem(dialog, "O atalho de \"" + a.name() + "\" é tratado pelo editor SQL e não pode ser alterado.",
                    "Atalho fixo", JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return a;
    }

    private void editSelected() {
        AppActions.AppAction a = selectedCustomizable();
        if (a == null) {
            return;
        }
        KeyStroke ks = captureKeyStroke(a);
        if (ks != null) {
            assign(a, ks);
        }
    }

    /**
     * Da o atalho {@code ks} a {@code a}. Se outra acao personalizavel ja usa
     * a mesma tecla, pergunta antes e a deixa sem atalho.
     */
    private void assign(AppActions.AppAction a, KeyStroke ks) {
        if (ks != null) {
            String fixed = actions.fixedOwner(ks);
            if (fixed != null) {
                Avisos.mensagem(dialog, AppActions.describe(ks) + " já é usado por: " + fixed + ".",
                        "Atalho indisponível", JOptionPane.WARNING_MESSAGE);
                return;
            }
            for (Map.Entry<AppActions.AppAction, KeyStroke> e : pending.entrySet()) {
                if (e.getKey() != a && ks.equals(e.getValue())) {
                    int opt = Avisos.confirmar(dialog,
                            AppActions.describe(ks) + " já é usado por \"" + e.getKey().name() + "\".\n"
                                    + "Passar o atalho para \"" + a.name() + "\" e deixar a outra ação sem atalho?",
                            "Atalho em uso", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
                    if (opt != JOptionPane.OK_OPTION) {
                        return;
                    }
                    e.setValue(null);
                    break;
                }
            }
        }
        pending.put(a, ks);
        model.fireTableDataChanged();
    }

    private void save() {
        for (Map.Entry<AppActions.AppAction, KeyStroke> e : pending.entrySet()) {
            if (!Objects.equals(e.getKey().accelerator(), e.getValue())) {
                e.getKey().setAccelerator(e.getValue());
            }
        }
        onSave.run();
        dialog.dispose();
    }

    /**
     * Janelinha que espera o usuario apertar a combinacao de teclas. Exige
     * Ctrl ou Alt (letras/numeros sozinhos atrapalhariam a digitacao), exceto
     * teclas de funcao (F1-F24) e Esc. Devolve {@code null} se cancelar.
     */
    private KeyStroke captureKeyStroke(AppActions.AppAction a) {
        KeyStroke[] result = { null };
        KeyStroke[] captured = { null };
        DialogShell shell = DialogShell.create(dialog, "Novo atalho", JDialog.ModalityType.APPLICATION_MODAL);
        JDialog d = shell.dialog();

        JLabel title = new JLabel("Pressione a nova combinação de teclas para \"" + a.name() + "\":");
        JTextField field = new JTextField(AppActions.describe(pending.get(a)));
        field.setEditable(false);
        field.setHorizontalAlignment(JTextField.CENTER);
        field.setFocusTraversalKeysEnabled(false); // Tab tambem pode ser capturado
        JLabel status = new JLabel(" ");
        status.setForeground(UIManager.getColor("Component.warning.focusedBorderColor"));

        JButton ok = new JButton("OK");
        ok.setEnabled(false);
        ok.addActionListener(e -> {
            result[0] = captured[0];
            d.dispose();
        });

        field.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                // Consome tudo: nem o Esc do DialogShell (fechar) nem o Tab
                // (trocar foco) podem agir enquanto se escolhe a tecla.
                e.consume();
                int code = e.getKeyCode();
                if (code == KeyEvent.VK_SHIFT || code == KeyEvent.VK_CONTROL || code == KeyEvent.VK_ALT
                        || code == KeyEvent.VK_META || code == KeyEvent.VK_ALT_GRAPH || code == KeyEvent.VK_UNDEFINED) {
                    return;
                }
                int mods = e.getModifiersEx() & (InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK
                        | InputEvent.SHIFT_DOWN_MASK | InputEvent.META_DOWN_MASK);
                KeyStroke ks = KeyStroke.getKeyStroke(code, mods);
                field.setText(AppActions.describe(ks));
                boolean functionKey = (code >= KeyEvent.VK_F1 && code <= KeyEvent.VK_F12)
                        || (code >= KeyEvent.VK_F13 && code <= KeyEvent.VK_F24) || code == KeyEvent.VK_ESCAPE;
                boolean hasCommandModifier = (mods & (InputEvent.CTRL_DOWN_MASK | InputEvent.ALT_DOWN_MASK
                        | InputEvent.META_DOWN_MASK)) != 0;
                String problem = null;
                if (!functionKey && !hasCommandModifier) {
                    problem = "Use Ctrl ou Alt junto (ou uma tecla F1–F12).";
                } else if (actions.fixedOwner(ks) != null) {
                    problem = "Já usado por: " + actions.fixedOwner(ks);
                } else {
                    for (Map.Entry<AppActions.AppAction, KeyStroke> en : pending.entrySet()) {
                        if (en.getKey() != a && ks.equals(en.getValue())) {
                            problem = "Em uso por \"" + en.getKey().name() + "\" (pode transferir).";
                            break;
                        }
                    }
                }
                boolean blocked = problem != null && !problem.endsWith("(pode transferir).");
                status.setText(problem == null ? " " : problem);
                captured[0] = blocked ? null : ks;
                ok.setEnabled(!blocked);
            }
        });

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setBorder(BorderFactory.createEmptyBorder(14, 14, 4, 14));
        body.add(title, BorderLayout.NORTH);
        body.add(field, BorderLayout.CENTER);
        body.add(status, BorderLayout.SOUTH);

        JButton cancel = new JButton("Cancelar");
        cancel.addActionListener(e -> d.dispose());
        Buttons.styleSecondary(cancel);
        Buttons.stylePrimary(ok);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 8));
        buttons.add(cancel);
        buttons.add(ok);

        shell.center(body).south(buttons);
        javax.swing.SwingUtilities.invokeLater(field::requestFocusInWindow);
        shell.show(440, 190);
        return result[0];
    }

    // ---------- Tabela ----------

    private final class Model extends AbstractTableModel {
        private static final long serialVersionUID = 1L;
        private final String[] columns = { "Categoria", "Ação", "Atalho" };

        @Override
        public int getRowCount() {
            return visible.size();
        }

        @Override
        public int getColumnCount() {
            return columns.length;
        }

        @Override
        public String getColumnName(int column) {
            return columns[column];
        }

        @Override
        public Object getValueAt(int row, int column) {
            AppActions.AppAction a = visible.get(row);
            return switch (column) {
                case 0 -> a.category();
                case 1 -> a.name();
                default -> {
                    String s = AppActions.describe(shortcutOf(a));
                    if (!a.customizable()) {
                        yield s + "  (fixo)";
                    }
                    boolean changed = !Objects.equals(pending.get(a), a.defaultAccelerator());
                    yield s.isEmpty() ? (changed ? "— (removido)" : "") : (changed ? s + "  •" : s);
                }
            };
        }
    }
}
