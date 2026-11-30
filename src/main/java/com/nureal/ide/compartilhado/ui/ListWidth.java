package com.nureal.ide.compartilhado.ui;

import java.awt.Component;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

import javax.swing.JList;
import javax.swing.ListCellRenderer;

/**
 * Largura de celula de uma {@link JList} calculada so pelos itens mais
 * largos, em vez de renderizar a lista INTEIRA.
 *
 * <p>Sem {@code fixedCellWidth}, a JList mede todas as celulas a cada mudanca
 * do modelo para achar a mais larga. Com renderers em HTML (historico,
 * queries salvas), cada medida monta e analisa o HTML da celula: com
 * centenas de itens, cada letra digitada na busca (e cada troca de conexao,
 * que refiltra as listas) custava centenas de analises de HTML na thread da
 * interface — a busca "travava". Aqui so os {@code samples} itens com maior
 * {@code weight} (ex.: texto mais comprido) sao medidos de verdade.
 */
public final class ListWidth {

    private ListWidth() {
    }

    /**
     * Ajusta {@code list.setFixedCellWidth} para a maior largura entre os
     * {@code samples} itens de {@code items} com maior {@code weight}; volta ao
     * calculo padrao do Swing (-1) se a lista estiver vazia.
     */
    public static <T> void fitToWidest(JList<T> list, List<T> items, ToIntFunction<T> weight, int samples) {
        if (items.isEmpty()) {
            list.setFixedCellWidth(-1);
            return;
        }
        List<T> candidates = new ArrayList<>(items);
        candidates.sort(Comparator.comparingInt(weight).reversed());
        ListCellRenderer<? super T> renderer = list.getCellRenderer();
        int width = 0;
        for (int i = 0; i < Math.min(samples, candidates.size()); i++) {
            // Indice -2: nenhuma linha real (nem a "sem hover" -1 que alguns
            // renderers comparam com a linha sob o mouse).
            Component c = renderer.getListCellRendererComponent(list, candidates.get(i), -2, false, false);
            width = Math.max(width, c.getPreferredSize().width);
        }
        list.setFixedCellWidth(width);
    }
}
