package com.nureal.ide.compartilhado.designsystem;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * Rail de navegacao do Nureal Design System — tira estreita e vertical de
 * icones, UM selecionado por vez (estilo "activity bar"), cada um com
 * icone + rotulo curto. Substitui um {@code JTabbedPane} quando a tela
 * precisa alternar entre VARIOS paineis que nao cabem visiveis ao mesmo
 * tempo (ver migracao de {@code MainWindow#buildLeftSide}).
 * <p>
 * O item selecionado ganha destaque por FUNDO (ver
 * {@link NTheme#surfaceBackground()}), nunca recolorindo o icone — evita
 * duplicar a logica de "icone preso na cor do tema anterior" que
 * {@link Buttons#bindThemedIcon} ja existe pra resolver (aqui so reage a
 * troca de TEMA, nunca a troca de SELECAO).
 * <p>
 * Itens de ACAO (ver {@link #addActionItem}) ficam no rodape do rail e nao
 * mudam a selecao — abrem um menu/dialogo, nao uma secao. Uma barra na cor
 * da marca ao lado do item selecionado indica que o painel da secao esta
 * aberto (ver {@link #setPanelOpen}); sem ela, o fundo continua marcando a
 * ultima secao usada.
 */
public final class NIconRail extends JPanel {

    private static final long serialVersionUID = 1L;
    private static final int ICON_SIZE = 20;
    private static final int ITEM_WIDTH = 64;
    /** Largura no modo compacto: so o icone (o nome fica na dica), como a barra de atividades do VS Code. */
    private static final int ITEM_WIDTH_COMPACT = 44;
    private static final int INDICATOR_WIDTH = 3;

    private final List<RailItem> items = new ArrayList<>();
    private Consumer<String> onSelect = id -> { };
    private String selectedId;
    private boolean panelOpen;
    private boolean indicatorOnRight;
    private boolean footerStarted;
    private boolean compact;

    public NIconRail() {
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createEmptyBorder(NTheme.SPACE_SM, 0, NTheme.SPACE_SM, 0));
    }

    /**
     * Item de acao no RODAPE do rail (ex.: "Ferramentas"): notifica o mesmo
     * listener de {@link #onSelect}, mas nunca vira o item selecionado.
     */
    public NIconRail addActionItem(String id, IconType icon, String label) {
        if (!footerStarted) {
            add(Box.createVerticalGlue());
            footerStarted = true;
        }
        RailItem item = new RailItem(id, icon, label, true, null);
        item.action = true;
        items.add(item);
        add(item);
        return this;
    }

    /** Liga/desliga a barra indicadora de "painel da secao aberto" no item selecionado. */
    public void setPanelOpen(boolean open) {
        if (open != panelOpen) {
            panelOpen = open;
            repaint();
        }
    }

    /** Desenha a barra indicadora do lado direito (rail a direita da janela, painel a esquerda dele). */
    public void setIndicatorOnRight(boolean onRight) {
        indicatorOnRight = onRight;
        repaint();
    }

    public NIconRail addItem(String id, IconType icon, String label) {
        RailItem item = new RailItem(id, icon, label, true, null);
        items.add(item);
        add(item);
        if (selectedId == null) {
            selectedId = id;
            item.setSelected(true);
        }
        return this;
    }

    /** Chamado com o {@code id} do item toda vez que a selecao muda (por clique, nunca programaticamente sozinho). */
    public NIconRail onSelect(Consumer<String> listener) {
        this.onSelect = listener;
        return this;
    }

    /** Cor esmaecida (alpha reduzido) pra itens PLACEHOLDER (ver {@link #addDisabledItem}) — mesmo tom mudo, so mais apagado. */
    private static Color dimmedColor() {
        Color c = NTheme.mutedColor();
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), 110);
    }

    /**
     * Componente Swing do item {@code id} — pra ancorar um popup flutuante
     * ao lado dele (ver {@code MainWindow#showObjectsPopup} e equivalentes).
     * Devolve o proprio rail se o id nao existir (fallback razoavel: ancora
     * na tira toda em vez de lancar excecao).
     */
    public JComponent anchorFor(String id) {
        for (RailItem item : items) {
            if (item.id != null && item.id.equals(id)) {
                return item;
            }
        }
        return this;
    }

    public void select(String id) {
        if (id.equals(selectedId)) {
            return;
        }
        applySelection(id);
    }

    /**
     * Clique de verdade (ver {@link RailItem}): SEMPRE notifica o listener,
     * mesmo re-clicando no item JA selecionado — ao contrario de
     * {@link #select}, que e a entrada PROGRAMATICA (idempotente de
     * proposito). Necessario pro caso de uso "cada icone abre/fecha seu
     * proprio popup flutuante" (ver {@code MainWindow#onRailItemSelected}):
     * o primeiro item fica selecionado por padrao desde {@link #addItem}
     * sem nenhum popup aberto ainda, entao o PRIMEIRO clique nele precisa
     * dispara o callback (idem clicar de novo no item atual pra fechar o
     * popup e reabrir depois) — {@link #select} sozinho nunca dispararia
     * nesse caso, pois o id ja bateria com {@code selectedId}.
     */
    private void onItemClicked(RailItem item) {
        if (!item.action) {
            applySelection(item.id);
        }
        onSelect.accept(item.id);
    }

    /**
     * Modo compacto (ver {@code Density}): rail mais estreito, so icones — o
     * rotulo de 9 px embaixo de cada icone e o que obrigava os 64 px de
     * largura, tirados do editor em telas de notebook.
     */
    public void setCompact(boolean value) {
        if (compact == value) {
            return;
        }
        compact = value;
        setBorder(BorderFactory.createEmptyBorder(value ? NTheme.SPACE_XS : NTheme.SPACE_SM, 0,
                value ? NTheme.SPACE_XS : NTheme.SPACE_SM, 0));
        for (RailItem item : items) {
            item.applyCompact(value);
        }
        revalidate();
        repaint();
    }

    private void applySelection(String id) {
        selectedId = id;
        for (RailItem item : items) {
            item.setSelected(item.id.equals(id));
        }
    }

    private final class RailItem extends JPanel {

        private static final long serialVersionUID = 1L;

        private final String id;
        private final String label;
        private final JLabel textLabel;
        private boolean selected;
        private boolean action;

        RailItem(String id, IconType icon, String label, boolean enabled, String tooltip) {
            this.id = id;
            this.label = label;
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(NTheme.SPACE_SM, NTheme.SPACE_XS, NTheme.SPACE_SM, NTheme.SPACE_XS));
            setAlignmentX(CENTER_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(enabled ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
            if (!enabled) {
                setToolTipText(tooltip);
            }

            JLabel iconLabel = new JLabel();
            iconLabel.setHorizontalAlignment(SwingConstants.CENTER);
            iconLabel.setAlignmentX(CENTER_ALIGNMENT);
            Buttons.bindThemedIcon(iconLabel, icon, ICON_SIZE, enabled ? NTheme::mutedColor : NIconRail::dimmedColor);

            textLabel = new JLabel(label);
            textLabel.setHorizontalAlignment(SwingConstants.CENTER);
            textLabel.setAlignmentX(CENTER_ALIGNMENT);
            textLabel.setFont(textLabel.getFont().deriveFont(9f));
            // Mesmo motivo de Buttons#bindThemedIcon: GridTheme.MUTED_TEXT e um
            // campo MUTAVEL (troca em MainWindow#toggleTheme) -- sem reagir ao
            // evento "UI", o texto ficaria preso na cor do tema anterior.
            textLabel.setForeground(enabled ? NTheme.mutedColor() : dimmedColor());
            textLabel.addPropertyChangeListener("UI",
                    e -> textLabel.setForeground(enabled ? NTheme.mutedColor() : dimmedColor()));

            add(iconLabel);
            add(textLabel);

            // Fundo do item SELECIONADO tambem precisa reagir a troca de tema
            // (mesmo raciocinio do icone/texto acima): sem isto, o item
            // marcado como ativo ficava com o destaque preso na cor de
            // superficie do tema ANTERIOR apos um toggleTheme() (bug visto
            // na revisao visual).
            addPropertyChangeListener("UI", e -> {
                if (selected) {
                    setBackground(NTheme.surfaceBackground());
                }
            });

            applyCompact(compact);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (enabled) {
                        onItemClicked(RailItem.this);
                    }
                }
            });
        }

        /** Rotulo visivel ou nao, respiro e largura do item — ver {@link NIconRail#setCompact}. */
        void applyCompact(boolean value) {
            textLabel.setVisible(!value);
            int v = value ? NTheme.SPACE_SM - 2 : NTheme.SPACE_SM;
            setBorder(BorderFactory.createEmptyBorder(v, NTheme.SPACE_XS, v, NTheme.SPACE_XS));
            if (value && getToolTipText() == null) {
                setToolTipText(label); // sem o rotulo, a dica e o unico lugar com o nome
            }
            // Preferred/maximum SO calculados com icone+rotulo ja adicionados
            // (senao capturam o tamanho de um painel ainda vazio) — altura
            // maxima = altura preferida trava o item no BoxLayout.Y_AXIS,
            // senao ele "esticava" pra dividir igualmente todo o espaco
            // vertical sobrando do rail entre os itens (icones espalhados
            // pela janela inteira em vez de empilhados no topo).
            setPreferredSize(null);
            setMaximumSize(null);
            Dimension pref = new Dimension(value ? ITEM_WIDTH_COMPACT : ITEM_WIDTH, getPreferredSize().height);
            setPreferredSize(pref);
            setMaximumSize(pref);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (selected && panelOpen) {
                g.setColor(GridTheme.BRAND_GREEN);
                int x = indicatorOnRight ? getWidth() - INDICATOR_WIDTH : 0;
                g.fillRect(x, 0, INDICATOR_WIDTH, getHeight());
            }
        }

        void setSelected(boolean selected) {
            this.selected = selected;
            setOpaque(selected);
            setBackground(selected ? NTheme.surfaceBackground() : null);
            repaint();
        }
    }
}
