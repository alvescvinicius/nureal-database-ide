package com.nureal.ide.resultados.grade;
import com.nureal.ide.compartilhado.designsystem.IconType;
import com.nureal.ide.compartilhado.designsystem.Icons;
import com.nureal.ide.compartilhado.designsystem.GridTheme;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.border.Border;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;

/**
 * Renderer do cabecalho da grade de resultados. Cada celula de cabecalho tem
 * DUAS zonas fixas, lado a lado, para que nada se desloque ou sobreponha
 * conforme o texto do nome muda:
 *
 * <pre>NOME DA COLUNA   [ zona de ordenacao, sempre a direita ]</pre>
 *
 * A zona de ordenacao ({@link #SORT_ZONE_WIDTH} px de largura) tem DUAS
 * setinhas EMPILHADAS, nao uma so: {@link #upArrow} (metade de cima) ordena
 * CRESCENTE ao ser clicada, {@link #downArrow} (metade de baixo) ordena
 * DECRESCENTE — cada uma independente, clicavel por si so (ver
 * {@link ResultTableHeader#arrowAtPoint}). A setinha da direcao ATIVA fica
 * destacada (cor {@link GridTheme#SORT_INDICATOR_ACTIVE}); a outra continua
 * cinza. Sem nenhuma das duas ativa, a coluna mantem a ordem original da
 * consulta (sem ordenacao) — nao ha mais um "meio-termo" de ciclo implicito,
 * so os dois estados explicitos que o usuario escolhe clicando. A zona e
 * SEMPRE reservada, ordenada a coluna ou nao, para o texto nunca "pular"
 * quando uma ordenacao e aplicada/removida em qualquer coluna da grade.
 *
 * NAO ha icone de PK/FK aqui (pedido explicito do usuario — poluia o
 * cabecalho); essa informacao continua disponivel sob demanda no popup de
 * hover ({@link ColumnMetadataPopup}) e no dialogo "Informacoes da coluna",
 * ambos alimentados pelo mesmo {@link MetadataSource} independente desta
 * classe.
 */
public final class ColumnHeaderRenderer implements TableCellRenderer {

    static final int SORT_ZONE_WIDTH = 18;
    /** Largura fixa do icone de filtro (funil), reservada a esquerda da zona de ordenacao — ver {@link #FILTER_ZONE_WIDTH}. */
    static final int FILTER_ZONE_WIDTH = 16;

    /** Fonte de metadados (PK/FK) para o popup de hover/dialogo de informacoes da coluna. Pode devolver {@code null}. */
    @FunctionalInterface
    public interface MetadataSource {
        ColumnMetadata metadataFor(int modelColumn);
    }

    /** Diz se a coluna tem um autofiltro de valores ativo (ver {@link ColumnValueFilter}) — usado so para colorir o icone de filtro. */
    @FunctionalInterface
    interface FilterActiveSource {
        boolean isActive(int modelColumn);
    }

    private final ColumnSorter sorter;
    private FilterActiveSource filterActiveSource = modelColumn -> false;

    private final JPanel panel = new JPanel(new BorderLayout(4, 0));
    private final JLabel nameLabel = new JLabel();
    private final JPanel rightZone = new JPanel(new BorderLayout(2, 0));
    private final JLabel filterIcon = new JLabel("", SwingConstants.CENTER);
    private final JPanel sortZone = new JPanel(new GridLayout(2, 1, 0, 0));
    // Texto vazio de proposito: o glifo em si agora vem de um Icon (ver
    // applySortIndicator), nao mais de um caractere Unicode "▲"/"▼" solto no
    // JLabel — o TEXTO do label passa a ser usado so para o numero de
    // prioridade da ordenacao multipla (ex.: "2"), quando houver, ao lado do
    // icone (ver ICON_TEXT_GAP/setHorizontalTextPosition abaixo).
    private final JLabel upArrow = new JLabel("", SwingConstants.CENTER);
    private final JLabel downArrow = new JLabel("", SwingConstants.CENTER);

    private final Border normalBorder = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 2, 1, GridTheme.HEADER_BORDER),
            BorderFactory.createEmptyBorder(5, 10, 5, 10));
    /** Borda usada na coluna "encontrada" (ver {@link #setHighlight}) — mesmo espaco interno, so a cor muda. */
    private final Border highlightBorder = BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 2, 1, GridTheme.HEADER_HIGHLIGHT_BORDER),
            BorderFactory.createEmptyBorder(5, 10, 5, 10));

    /** Indice de MODELO da coluna marcada pela busca (ver {@link ResultGrid#highlightSelectedColumn}), ou -1 se nenhuma. */
    private int highlightModelColumn = -1;

    /**
     * Coluna (indice de MODELO) sob o mouse agora, ou -1. Funil e setas so
     * sao DESENHADOS nela (ou numa coluna com ordenacao/filtro ativo): antes
     * apareciam em todas as colunas o tempo todo, um ruido visual em cada
     * cabecalho. As zonas de clique continuam do mesmo tamanho — e para
     * clicar o mouse ja esta em cima, entao os icones ja estao visiveis.
     */
    private int hoverModelColumn = -1;

    ColumnHeaderRenderer(ColumnSorter sorter) {
        this.sorter = sorter;

        panel.setOpaque(true);
        panel.setBackground(GridTheme.HEADER_BACKGROUND);
        panel.setBorder(normalBorder);

        nameLabel.setForeground(GridTheme.HEADER_FOREGROUND);
        nameLabel.setHorizontalAlignment(SwingConstants.LEFT);

        Font arrowFont = upArrow.getFont().deriveFont(Font.BOLD, 8f);
        upArrow.setFont(arrowFont);
        downArrow.setFont(arrowFont);
        // Numero de prioridade (multi-sort) cola por cima, a direita do
        // icone, sem alargar a zona fixa de 18px (ver SORT_ZONE_WIDTH) —
        // mesma leitura visual "▲2" de antes, so que agora o "▲" e um Icon
        // vetorial e o "2" continua sendo o texto do proprio JLabel.
        upArrow.setIconTextGap(1);
        downArrow.setIconTextGap(1);
        upArrow.setHorizontalTextPosition(SwingConstants.RIGHT);
        downArrow.setHorizontalTextPosition(SwingConstants.RIGHT);
        sortZone.setOpaque(false);
        sortZone.setPreferredSize(new Dimension(SORT_ZONE_WIDTH, 1));
        sortZone.add(upArrow);
        sortZone.add(downArrow);

        filterIcon.setPreferredSize(new Dimension(FILTER_ZONE_WIDTH, 1));

        rightZone.setOpaque(false);
        rightZone.add(filterIcon, BorderLayout.WEST);
        rightZone.add(sortZone, BorderLayout.EAST);

        panel.add(nameLabel, BorderLayout.CENTER);
        panel.add(rightZone, BorderLayout.EAST);
    }

    /** Ligado uma unica vez por {@link ResultGrid} depois de criar o {@link ColumnValueFilter} desta grade. */
    void setFilterActiveSource(FilterActiveSource source) {
        this.filterActiveSource = source;
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value,
            boolean isSelected, boolean hasFocus, int row, int viewColumn) {
        nameLabel.setText(value == null ? "" : value.toString());
        nameLabel.setFont(table.getTableHeader().getFont().deriveFont(Font.BOLD));

        int modelColumn = table.getColumnModel().getColumn(viewColumn).getModelIndex();
        boolean showControls = modelColumn == hoverModelColumn
                || sorter.orderOf(modelColumn) != SortOrder.UNSORTED
                || filterActiveSource.isActive(modelColumn);
        applySortIndicator(modelColumn);
        applyFilterIndicator(modelColumn);
        if (!showControls) {
            upArrow.setIcon(null);
            downArrow.setIcon(null);
            filterIcon.setIcon(null);
        } else if (modelColumn != hoverModelColumn) {
            // Coluna ordenada/filtrada fora do hover: so o indicador ATIVO
            // aparece (ex.: so a seta da direcao atual), sem os inativos.
            if (sorter.orderOf(modelColumn) != SortOrder.ASCENDING) {
                upArrow.setIcon(null);
            }
            if (sorter.orderOf(modelColumn) != SortOrder.DESCENDING) {
                downArrow.setIcon(null);
            }
            if (!filterActiveSource.isActive(modelColumn)) {
                filterIcon.setIcon(null);
            }
        }

        boolean highlighted = highlightModelColumn >= 0 && modelColumn == highlightModelColumn;
        panel.setBackground(highlighted ? GridTheme.HEADER_HIGHLIGHT_BACKGROUND : GridTheme.HEADER_BACKGROUND);
        panel.setBorder(highlighted ? highlightBorder : normalBorder);

        Integer height = null;
        JTableHeader header = table.getTableHeader();
        if (header != null) {
            height = header.getHeight();
        }
        if (height != null && height > 0) {
            panel.setPreferredSize(new Dimension(panel.getPreferredSize().width, height));
        }
        return panel;
    }

    /**
     * Marca (ou limpa, com {@code -1}) a coluna "encontrada" pela busca de
     * coluna do {@link ResultGrid} — quem chama e responsavel por pedir o
     * repaint do cabecalho depois (o renderer nao guarda referencia a ele).
     */
    void setHighlight(int modelColumn) {
        this.highlightModelColumn = modelColumn;
    }

    /** Atualiza a coluna sob o mouse; {@code true} se mudou (quem chama repinta o cabecalho). */
    boolean setHoverColumn(int modelColumn) {
        if (hoverModelColumn == modelColumn) {
            return false;
        }
        hoverModelColumn = modelColumn;
        return true;
    }

    /** Indice de MODELO da coluna atualmente marcada, ou {@code -1} se nenhuma — ver {@link ResultGrid#installColumnHighlightClearOnClick}. */
    int highlightedColumn() {
        return highlightModelColumn;
    }

    /** Tamanho do icone de seta — pequeno de proposito para caber nos ~9px de altura de cada metade da zona de ordenacao. */
    private static final int ARROW_ICON_SIZE = 9;
    private static final int FILTER_ICON_SIZE = 11;

    /**
     * Icone de funil (autofiltro estilo Excel, ver {@link ColumnFilterPopup}):
     * cor de destaque ({@link GridTheme#SORT_INDICATOR_ACTIVE}) quando a
     * coluna tem um filtro de valores ativo, cinza discreto caso contrario —
     * mesma convencao visual ja usada pelas setinhas de ordenacao.
     */
    private void applyFilterIndicator(int modelColumn) {
        boolean active = filterActiveSource.isActive(modelColumn);
        filterIcon.setIcon(Icons.get(IconType.FILTER, FILTER_ICON_SIZE,
                active ? GridTheme.SORT_INDICATOR_ACTIVE : GridTheme.SORT_INDICATOR_INACTIVE));
        filterIcon.setToolTipText(active ? "Filtro ativo nesta coluna — clique para ajustar" : "Filtrar esta coluna");
    }

    /**
     * Cada setinha reflete SO a sua propria direcao — nunca as duas ativas ao
     * mesmo tempo (a coluna esta ordenada ascendente OU descendente OU nem
     * uma das duas). O numero de prioridade (quando ha ordenacao multipla,
     * Ctrl+clique) aparece grudado na setinha ativa, a mesma convencao de
     * antes (ex.: "▲2") — so que agora o "▲"/"▼" e um {@link IconType#SORT_ASCENDING}/
     * {@link IconType#SORT_DESCENDING} de verdade (ver {@link Icons}), nao um
     * glifo de texto Unicode direto no JLabel (unico lugar do app que ainda
     * fazia isso). Como a cor precisa mudar dinamicamente entre ativa/inativa
     * a cada repaint, o Icon e recriado aqui a cada chamada (nao da pra so
     * trocar o foreground do JLabel como antes — um Icon ja nasce com a cor
     * "assada" nele).
     */
    private void applySortIndicator(int modelColumn) {
        SortOrder order = sorter.orderOf(modelColumn);
        int priority = sorter.priorityOf(modelColumn);
        String suffix = (sorter.isMultiSort() && priority > 0) ? String.valueOf(priority) : "";

        boolean ascActive = order == SortOrder.ASCENDING;
        boolean descActive = order == SortOrder.DESCENDING;

        upArrow.setIcon(Icons.get(IconType.SORT_ASCENDING, ARROW_ICON_SIZE,
                ascActive ? GridTheme.SORT_INDICATOR_ACTIVE : GridTheme.SORT_INDICATOR_INACTIVE));
        upArrow.setText(ascActive ? suffix : "");
        upArrow.setForeground(ascActive ? GridTheme.SORT_INDICATOR_ACTIVE : GridTheme.SORT_INDICATOR_INACTIVE);

        downArrow.setIcon(Icons.get(IconType.SORT_DESCENDING, ARROW_ICON_SIZE,
                descActive ? GridTheme.SORT_INDICATOR_ACTIVE : GridTheme.SORT_INDICATOR_INACTIVE));
        downArrow.setText(descActive ? suffix : "");
        downArrow.setForeground(descActive ? GridTheme.SORT_INDICATOR_ACTIVE : GridTheme.SORT_INDICATOR_INACTIVE);
    }
}
