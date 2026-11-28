package com.nureal.ide.compartilhado.designsystem;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import javax.swing.Icon;
import javax.swing.UIManager;

/**
 * Icone composto: um icone de apoio (ex.: bolinha de status) seguido de um
 * selo de texto curto na cor dada — mesmo visual do {@link NBadge} (fundo
 * translucido, texto solido), para usar onde so cabe um {@link Icon}, como
 * o titulo de uma aba. Ex.: aba de conexao "● PROD nome".
 */
public final class ChipIcon implements Icon {

    private static final int GAP = 5;
    private static final int PAD_X = 5;
    private static final int HEIGHT = 15;

    private final Icon leading;
    private final String text;
    private final Color color;
    private final Font font;
    private final int textWidth;

    public ChipIcon(Icon leading, String text, Color color) {
        this.leading = leading;
        this.text = text;
        this.color = color;
        Font base = UIManager.getFont("Label.font");
        this.font = (base != null ? base : new Font(Font.SANS_SERIF, Font.PLAIN, 12)).deriveFont(Font.BOLD, 9.5f);
        Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        try {
            this.textWidth = g.getFontMetrics(font).stringWidth(text);
        } finally {
            g.dispose();
        }
    }

    @Override
    public int getIconWidth() {
        int lead = (leading != null) ? leading.getIconWidth() + GAP : 0;
        return lead + textWidth + 2 * PAD_X;
    }

    @Override
    public int getIconHeight() {
        return Math.max(HEIGHT, leading != null ? leading.getIconHeight() : 0);
    }

    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        int h = getIconHeight();
        int cx = x;
        if (leading != null) {
            leading.paintIcon(c, g, cx, y + (h - leading.getIconHeight()) / 2);
            cx += leading.getIconWidth() + GAP;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int chipW = textWidth + 2 * PAD_X;
            int chipY = y + (h - HEIGHT) / 2;
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 45));
            g2.fillRoundRect(cx, chipY, chipW, HEIGHT, HEIGHT, HEIGHT);
            g2.setFont(font);
            g2.setColor(color);
            FontMetrics fm = g2.getFontMetrics();
            int baseline = chipY + (HEIGHT - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(text, cx + PAD_X, baseline);
        } finally {
            g2.dispose();
        }
    }
}
