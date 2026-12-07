package com.nureal.ide.compartilhado.designsystem;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.SwingConstants;

/**
 * Selo compacto (pilula) do Nureal Design System — contagem/status curto ao
 * lado de um objeto (ex.: numero de linhas, "Ativo", tipo de tabela). Fundo
 * translucido na cor semantica (alpha 40 sobre a cor do selo), texto
 * solido na mesma cor — nunca uma cor fixa por fora do {@link NAccent}.
 */
public final class NBadge extends JLabel {

    private static final long serialVersionUID = 1L;

    private Color fill;

    public NBadge(String text) {
        this(text, NAccent.NEUTRAL);
    }

    public NBadge(String text, NAccent accent) {
        this(text, NTheme.accentColor(accent));
    }

    /** Selo numa cor arbitraria (ex.: cor do ambiente da conexao) — fundo translucido, texto solido. */
    public NBadge(String text, Color color) {
        super(text);
        this.fill = new Color(color.getRed(), color.getGreen(), color.getBlue(), 40);
        setOpaque(false);
        setHorizontalAlignment(SwingConstants.CENTER);
        setFont(Typography.tamanho(getFont(), Font.BOLD, Typography.MINI));
        setForeground(color);
        setBorder(BorderFactory.createEmptyBorder(2, NTheme.SPACE_SM, 2, NTheme.SPACE_SM));
    }

    /** Troca texto e cor sem recriar o selo. */
    public void setBadge(String text, Color color) {
        setText(text);
        this.fill = new Color(color.getRed(), color.getGreen(), color.getBlue(), 40);
        setForeground(color);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(fill);
        g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
        g2.dispose();
        super.paintComponent(g);
    }
}
