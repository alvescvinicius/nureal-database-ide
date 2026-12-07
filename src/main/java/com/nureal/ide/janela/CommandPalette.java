package com.nureal.ide.janela;

import com.nureal.ide.compartilhado.designsystem.Typography;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Point;
import java.awt.Window;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.designsystem.Spacing;
import com.nureal.ide.compartilhado.ui.HtmlText;

/**
 * Paleta de comandos (Ctrl+Shift+P): uma caixa de busca no topo da janela que
 * lista acoes e objetos do esquema pelo nome. Digitar filtra (todas as
 * palavras precisam aparecer, sem diferenciar maiusculas nem acentos);
 * setas escolhem, Enter executa, Esc fecha.
 */
final class CommandPalette {

    /** Um item da paleta: o que mostrar e o que fazer. */
    record Item(String label, String category, String shortcut, boolean enabled, Runnable action) {
    }

    static final int MAX_VISIBLE = 12;

    private final JDialog dialog;
    private final JTextField search = new JTextField();
    private final DefaultListModel<Item> model = new DefaultListModel<>();
    private final JList<Item> list = new JList<>(model);
    private final List<Item> all;

    CommandPalette(Window owner, List<Item> items) {
        this.all = List.copyOf(items);
        dialog = new JDialog(owner);
        dialog.setUndecorated(true);
        dialog.getRootPane().setWindowDecorationStyle(JRootPane.NONE);

        search.putClientProperty("JTextField.placeholderText", "Digite um comando ou o nome de um objeto...");
        search.setFont(Typography.tamanho(search.getFont(), Typography.CORPO));

        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new Renderer());
        list.setVisibleRowCount(MAX_VISIBLE);
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() >= 1 && list.locationToIndex(e.getPoint()) >= 0) {
                    runSelected();
                }
            }
        });

        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filter();
            }
        });
        search.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                switch (e.getKeyCode()) {
                    case KeyEvent.VK_DOWN -> move(1);
                    case KeyEvent.VK_UP -> move(-1);
                    case KeyEvent.VK_PAGE_DOWN -> move(MAX_VISIBLE);
                    case KeyEvent.VK_PAGE_UP -> move(-MAX_VISIBLE);
                    case KeyEvent.VK_ENTER -> runSelected();
                    case KeyEvent.VK_ESCAPE -> close();
                    default -> {
                        return;
                    }
                }
                e.consume();
            }
        });

        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(BorderFactory.createEmptyBorder());

        JPanel content = new JPanel(new BorderLayout(0, Spacing.SM));
        content.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(GridTheme.HEADER_BORDER, 1, true),
                BorderFactory.createEmptyBorder(Spacing.SM, Spacing.SM, Spacing.SM, Spacing.SM)));
        content.add(search, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        dialog.setContentPane(content);

        dialog.addWindowFocusListener(new WindowAdapter() {
            @Override
            public void windowLostFocus(WindowEvent e) {
                close();
            }
        });
        filter();
    }

    /** Mostra centralizada no topo da janela dona, com foco na busca. */
    void show(Window owner) {
        dialog.pack();
        int width = Math.min(640, Math.max(420, owner.getWidth() / 2));
        dialog.setSize(width, dialog.getHeight());
        Point p = owner.getLocationOnScreen();
        dialog.setLocation(p.x + (owner.getWidth() - width) / 2, p.y + 70);
        dialog.setVisible(true);
        search.requestFocusInWindow();
    }

    void close() {
        dialog.dispose();
    }

    boolean isShowing() {
        return dialog.isShowing();
    }

    // ---------- internos ----------

    private void filter() {
        String[] words = normalize(search.getText()).trim().split("\\s+");
        model.clear();
        for (Item item : all) {
            String hay = normalize(item.label() + " " + item.category());
            boolean match = true;
            for (String w : words) {
                if (!w.isEmpty() && !hay.contains(w)) {
                    match = false;
                    break;
                }
            }
            if (match) {
                model.addElement(item);
            }
        }
        selectFirstEnabled(0, 1);
    }

    private void move(int delta) {
        if (model.isEmpty()) {
            return;
        }
        int from = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + delta));
        selectFirstEnabled(from, delta >= 0 ? 1 : -1);
    }

    /** Seleciona o primeiro item habilitado a partir de {@code from} (na direcao {@code step}). */
    private void selectFirstEnabled(int from, int step) {
        for (int i = from; i >= 0 && i < model.size(); i += step) {
            if (model.get(i).enabled()) {
                list.setSelectedIndex(i);
                list.ensureIndexIsVisible(i);
                return;
            }
        }
        if (model.isEmpty() || list.getSelectedIndex() < 0) {
            list.clearSelection();
        }
    }

    private void runSelected() {
        Item item = list.getSelectedValue();
        if (item == null || !item.enabled()) {
            return;
        }
        close();
        item.action().run();
    }

    static String normalize(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(Locale.ROOT);
    }

    /** Linha: nome a esquerda (categoria em cinza) e atalho a direita; itens indisponiveis esmaecidos. */
    private static final class Renderer implements ListCellRenderer<Item> {
        private final JPanel row = new JPanel(new BorderLayout(Spacing.SM, 0));
        private final JLabel label = new JLabel();
        private final JLabel shortcut = new JLabel();

        Renderer() {
            row.setBorder(BorderFactory.createEmptyBorder(4, Spacing.SM, 4, Spacing.SM));
            row.add(label, BorderLayout.CENTER);
            row.add(shortcut, BorderLayout.EAST);
            shortcut.setFont(Typography.tamanho(shortcut.getFont(), Font.PLAIN, Typography.LEGENDA));
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Item> list, Item value, int index,
                boolean isSelected, boolean cellHasFocus) {
            Color fg = !value.enabled() ? GridTheme.MUTED_TEXT
                    : isSelected ? list.getSelectionForeground() : list.getForeground();
            row.setOpaque(isSelected && value.enabled());
            row.setBackground(list.getSelectionBackground());
            label.setForeground(fg);
            label.setText("<html>" + HtmlText.escape(value.label()) + "&nbsp;&nbsp;<span style='color:"
                    + HtmlText.hex(GridTheme.MUTED_TEXT) + "'>" + HtmlText.escape(value.category()) + "</span></html>");
            shortcut.setForeground(GridTheme.MUTED_TEXT);
            shortcut.setText(value.shortcut() == null ? "" : value.shortcut());
            return row;
        }
    }
}
