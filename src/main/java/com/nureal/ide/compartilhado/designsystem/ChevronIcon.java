package com.nureal.ide.compartilhado.designsystem;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.function.Supplier;

import javax.swing.Icon;

/**
 * Seta pequena para baixo ({@code ▾}) desenhada com traco — usada nos menus
 * suspensos (ver {@link SplitButton}) e no seletor de esquema do cartao de
 * conexao. Desenhada (e nao o caractere Unicode "▾") porque varias fontes
 * nao tem o glifo e mostram um quadrado vazio no lugar.
 */
public final class ChevronIcon implements Icon {

    private final Supplier<Color> color;
    private final int width;

    /** @param color lido a cada pintura (acompanha troca de tema e estado do componente) */
    public ChevronIcon(Supplier<Color> color) {
        this(color, 8);
    }

    public ChevronIcon(Supplier<Color> color, int width) {
        this.color = color;
        this.width = width;
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        Color base = color.get();
        g2.setColor(c != null && !c.isEnabled() ? new Color(base.getRed(), base.getGreen(), base.getBlue(), 90) : base);
        g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        float w = width - 2f;
        float h = getIconHeight();
        float top = y + (h - w / 2f) / 2f;
        g2.draw(new java.awt.geom.Line2D.Float(x + 1, top, x + 1 + w / 2f, top + w / 2f));
        g2.draw(new java.awt.geom.Line2D.Float(x + 1 + w / 2f, top + w / 2f, x + 1 + w, top));
        g2.dispose();
    }

    @Override
    public int getIconWidth() {
        return width;
    }

    @Override
    public int getIconHeight() {
        return width - 1;
    }
}
