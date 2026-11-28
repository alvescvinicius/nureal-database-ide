package com.nureal.ide.compartilhado.designsystem;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.util.function.Supplier;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;

/**
 * Botao com menu suspenso COLADO: a acao principal e uma seta para baixo logo
 * ao lado, lidas como um controle unico ("Executar ▾").
 * <p>
 * Dois estilos:
 * <ul>
 *   <li><b>primario</b> (botao principal com texto branco, ex.: "Executar") —
 *       este painel pinta UM bloco arredondado na cor do botao, cobrindo
 *       botao e seta, com uma divisoria translucida entre eles; hover/clique
 *       em qualquer metade realca o bloco inteiro. Sem isto o FlatLaf pintava
 *       dois botoes separados (um arredondado e um quadrado) com uma fresta.</li>
 *   <li><b>icone</b> (botoes de barra) — cada metade mantem o realce de hover
 *       do FlatLaf, coladas, com uma divisoria fina.</li>
 * </ul>
 */
public final class SplitButton extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final int ARC = 8;

    private final JButton main;
    private final JButton arrow;
    private final int arrowWidth;
    private int controlHeight;

    /**
     * @param main botao principal ja estilizado (primario ou so de icone)
     * @param menuTooltip dica da seta
     * @param menu monta o menu na hora do clique (estado sempre atual)
     */
    public SplitButton(JButton main, String menuTooltip, Supplier<JPopupMenu> menu) {
        this.main = main;
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.X_AXIS));

        arrow = new JButton(new ChevronIcon(() -> isPrimary() ? Color.WHITE : GridTheme.MUTED_TEXT)) {
            private static final long serialVersionUID = 1L;

            @Override
            public Dimension getPreferredSize() {
                return new Dimension(arrowWidth, height());
            }

            @Override
            public Dimension getMinimumSize() {
                return getPreferredSize();
            }

            @Override
            public Dimension getMaximumSize() {
                return getPreferredSize();
            }
        };
        arrowWidth = isPrimary() ? 26 : 20;
        arrow.setToolTipText(menuTooltip);
        arrow.getAccessibleContext().setAccessibleName(menuTooltip);
        arrow.setFocusable(false);
        arrow.addActionListener(e -> {
            JPopupMenu m = menu.get();
            if (m != null && m.getComponentCount() > 0) {
                m.show(this, 0, getHeight() + 2);
            }
        });

        add(main);
        add(arrow);
        syncStyle();

        // Habilitar/desabilitar o principal leva a seta junto; hover/clique
        // em qualquer metade repinta o bloco (estilo primario).
        main.addPropertyChangeListener("enabled", e -> arrow.setEnabled(main.isEnabled()));
        arrow.setEnabled(main.isEnabled());
        main.getModel().addChangeListener(e -> repaint());
        arrow.getModel().addChangeListener(e -> repaint());
    }

    /** Altura comum do controle (0 = a altura natural do botao principal). */
    public void setControlHeight(int height) {
        this.controlHeight = height;
        if (height > 0) {
            Dimension d = main.getPreferredSize();
            main.setPreferredSize(new Dimension(d.width, height));
            main.setMaximumSize(main.getPreferredSize());
        }
        revalidate();
    }

    /** Reaplica o estilo (chamar depois de mudar a cor/texto do principal, ex.: Executar ↔ Parar). */
    public void syncStyle() {
        boolean primary = isPrimary();
        for (JButton b : new JButton[] { main, arrow }) {
            b.setContentAreaFilled(!primary);
            b.setBorderPainted(!primary);
            b.setOpaque(false);
            b.setFocusPainted(false);
        }
        if (primary) {
            arrow.setBorder(BorderFactory.createEmptyBorder());
        } else {
            Buttons.styleIconButton(arrow);
            arrow.setMargin(new Insets(2, 2, 2, 2));
        }
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int splitX = main.getWidth();
        if (isPrimary()) {
            g2.setColor(blockColor());
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
            g2.setColor(new Color(255, 255, 255, 70));
            g2.fillRect(splitX, 6, 1, getHeight() - 12);
        } else {
            g2.setColor(GridTheme.HEADER_BORDER);
            g2.fillRect(splitX, 7, 1, getHeight() - 14);
        }
        g2.dispose();
    }

    private Color blockColor() {
        Color base = main.getBackground();
        if (!main.isEnabled()) {
            return new Color(base.getRed(), base.getGreen(), base.getBlue(), 110);
        }
        boolean pressed = main.getModel().isPressed() || arrow.getModel().isPressed();
        boolean hover = main.getModel().isRollover() || arrow.getModel().isRollover();
        if (pressed) {
            return mix(base, Color.BLACK, 0.15f);
        }
        return hover ? mix(base, Color.WHITE, 0.10f) : base;
    }

    private int height() {
        return controlHeight > 0 ? controlHeight : main.getPreferredSize().height;
    }

    private boolean isPrimary() {
        return Color.WHITE.equals(main.getForeground());
    }

    private static Color mix(Color a, Color b, float t) {
        return new Color(Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }
}
