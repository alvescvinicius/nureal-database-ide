package com.nureal.ide.conexao.tela;

import com.nureal.ide.compartilhado.designsystem.Buttons;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JColorChooser;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

import com.nureal.ide.compartilhado.designsystem.GridTheme;
import com.nureal.ide.compartilhado.designsystem.NBadge;
import com.nureal.ide.compartilhado.ui.DialogUtil;
import com.nureal.ide.conexao.Environment;
import com.nureal.ide.conexao.EnvironmentColors;

/**
 * "Cores dos ambientes": o usuario escolhe a cor de DEV, HML e PROD (selo da
 * conexao, aba, pilula). Sugestoes prontas que funcionam nos temas claro e
 * escuro, mais "Outra cor..." livre. Previa ao vivo; "Restaurar padrao"
 * volta as cores de fabrica.
 */
public final class EnvironmentColorsDialog {

    /** Sugestoes (legiveis em fundo claro e escuro). */
    static final List<Color> SUGGESTED = List.of(
            new Color(0x1E9147), // verde
            new Color(0x14A3A3), // verde-agua
            new Color(0x3B82C4), // azul
            new Color(0x6366F1), // indigo
            new Color(0xB05CC8), // roxo
            new Color(0xD6478F), // magenta
            new Color(0xD4A017), // ambar
            new Color(0xE07A2F), // laranja
            new Color(0xE06C6C), // coral
            new Color(0xD93A3A), // vermelho
            new Color(0x64748B)); // ardosia

    private EnvironmentColorsDialog() {
    }

    /** Mostra a janela; {@code true} se o usuario salvou mudancas. */
    public static boolean show(Component parent) {
        Component o = DialogUtil.owner(parent);
        Window owner = (o instanceof Window w) ? w : javax.swing.SwingUtilities.getWindowAncestor(o);
        JDialog dialog = new JDialog(owner, "Cores dos ambientes", java.awt.Dialog.ModalityType.APPLICATION_MODAL);

        Map<Environment, Color> chosen = new EnumMap<>(Environment.class);
        Map<Environment, NBadge> previews = new EnumMap<>(Environment.class);
        Map<Environment, List<Swatch>> swatchesByEnv = new EnumMap<>(Environment.class);
        for (Environment env : Environment.values()) {
            chosen.put(env, env.color());
        }

        JPanel rows = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 0, 6, 12);
        gc.anchor = GridBagConstraints.WEST;
        int row = 0;
        for (Environment env : Environment.values()) {
            NBadge preview = new NBadge(env.badge(), chosen.get(env));
            preview.setPreferredSize(new Dimension(52, 20));
            previews.put(env, preview);

            JPanel swatches = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
            swatches.setOpaque(false);
            java.util.ArrayList<Swatch> list = new java.util.ArrayList<>();
            Runnable refresh = () -> {
                preview.setBadge(env.badge(), chosen.get(env));
                for (Swatch s : list) {
                    s.setSelected(s.color.equals(chosen.get(env)));
                }
            };
            for (Color c : SUGGESTED) {
                Swatch s = new Swatch(c);
                s.addActionListener(e -> {
                    chosen.put(env, c);
                    refresh.run();
                });
                list.add(s);
                swatches.add(s);
            }
            JButton other = new JButton("Outra cor...");
            Buttons.styleSecondary(other);
            other.addActionListener(e -> {
                Color picked = JColorChooser.showDialog(dialog, "Cor de " + env.label(), chosen.get(env));
                if (picked != null) {
                    chosen.put(env, new Color(picked.getRGB() & 0xFFFFFF));
                    refresh.run();
                }
            });
            swatches.add(javax.swing.Box.createHorizontalStrut(6));
            swatches.add(other);
            swatchesByEnv.put(env, list);
            refresh.run();

            gc.gridy = row++;
            gc.gridx = 0;
            JLabel name = new JLabel(env.label());
            rows.add(name, gc);
            gc.gridx = 1;
            rows.add(preview, gc);
            gc.gridx = 2;
            rows.add(swatches, gc);
        }

        JLabel hint = new JLabel("A cor aparece no selo da conexão, na aba e na pilula da barra superior.");
        hint.setForeground(GridTheme.MUTED_TEXT);

        JButton reset = new JButton("Restaurar padrão");
        Buttons.styleSecondary(reset);
        reset.addActionListener(e -> {
            for (Environment env : Environment.values()) {
                chosen.put(env, env.defaultColor());
                previews.get(env).setBadge(env.badge(), env.defaultColor());
                for (Swatch s : swatchesByEnv.get(env)) {
                    s.setSelected(s.color.equals(env.defaultColor()));
                }
            }
        });
        JButton cancel = new JButton("Cancelar");
        Buttons.styleSecondary(cancel);
        JButton save = new JButton("Salvar");
        Buttons.stylePrimary(save);
        boolean[] saved = new boolean[1];
        cancel.addActionListener(e -> dialog.dispose());
        save.addActionListener(e -> {
            EnvironmentColors.apply(chosen);
            saved[0] = true;
            dialog.dispose();
        });

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        left.add(reset);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.add(cancel);
        right.add(save);
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.add(left, BorderLayout.WEST);
        buttons.add(right, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout(0, 12));
        content.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));
        content.add(rows, BorderLayout.NORTH);
        content.add(hint, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(save);
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
        return saved[0];
    }

    /** Bolinha de cor clicavel; a selecionada ganha um anel. */
    static final class Swatch extends JButton {
        private static final long serialVersionUID = 1L;
        final Color color;
        private boolean selectedColor;

        Swatch(Color color) {
            this.color = color;
            Dimension d = new Dimension(22, 22);
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(EnvironmentColors.toHex(color));
            getAccessibleContext().setAccessibleName("Cor " + EnvironmentColors.toHex(color));
        }

        @Override
        public void setSelected(boolean selected) {
            this.selectedColor = selected;
            repaint();
        }

        @Override
        public boolean isSelected() {
            return selectedColor;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int size = Math.min(getWidth(), getHeight());
            int inset = selectedColor ? 4 : 3;
            g2.setColor(color);
            g2.fillOval(inset, inset, size - 2 * inset, size - 2 * inset);
            if (selectedColor || getModel().isRollover()) {
                g2.setStroke(new BasicStroke(selectedColor ? 2f : 1f));
                g2.setColor(selectedColor ? GridTheme.HEADER_FOREGROUND : GridTheme.MUTED_TEXT);
                g2.drawOval(1, 1, size - 3, size - 3);
            }
            g2.dispose();
        }
    }
}
