package com.nureal.ide.janela;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.util.function.IntSupplier;

/**
 * Layout da barra superior: {@code [conexao] [execucao ...] ... [icones]}.
 * <ul>
 * <li>A pilula de conexao fica na ponta ESQUERDA, em cima do painel lateral,
 * ocupando a largura ate o editor (entre a largura natural dela e
 * {@code maxPillWidth});</li>
 * <li>o grupo de execucao (Executar, Formatar, Plano, Salvar) comeca
 * ALINHADO com o editor SQL ({@code editorX}), perto do script que ele
 * executa — ou logo depois da pilula, se o painel lateral estiver estreito
 * ou fechado;</li>
 * <li>os icones utilitarios ficam na ponta direita.</li>
 * </ul>
 * Para alinhar com o editor, a pilula pode encolher ate o minimo dela (so o
 * esquema encurta, o nome nunca); se nem assim couber em cima do painel
 * (painel estreito/fechado ou nome muito longo), a execucao vem logo depois
 * da pilula. Em janela estreita, a execucao se aproxima da pilula e, por
 * ultimo, a pilula encolhe ate o minimo. Todos os
 * controles ficam com a mesma altura ({@code controlHeight}), centralizados.
 */
final class ToolbarLayout implements LayoutManager {

    private final Component pill;
    private final Component actions;
    private final Component trailing;
    /** X da borda esquerda do editor, em coordenadas da barra; negativo = desconhecido. */
    private final IntSupplier editorX;
    private final IntSupplier controlHeight;
    private final IntSupplier maxPillWidth;
    private final int gap;

    ToolbarLayout(Component pill, Component actions, Component trailing, IntSupplier editorX,
            IntSupplier controlHeight, IntSupplier maxPillWidth, int gap) {
        this.pill = pill;
        this.actions = actions;
        this.trailing = trailing;
        this.editorX = editorX;
        this.controlHeight = controlHeight;
        this.maxPillWidth = maxPillWidth;
        this.gap = gap;
    }

    @Override
    public void addLayoutComponent(String name, Component comp) {
        // componentes fixos, passados no construtor
    }

    @Override
    public void removeLayoutComponent(Component comp) {
        // componentes fixos, passados no construtor
    }

    @Override
    public Dimension preferredLayoutSize(Container parent) {
        return size(parent, pill.getPreferredSize().width);
    }

    @Override
    public Dimension minimumLayoutSize(Container parent) {
        return size(parent, pill.getMinimumSize().width);
    }

    private Dimension size(Container parent, int pillWidth) {
        Insets in = parent.getInsets();
        int w = in.left + pillWidth + gap + actions.getPreferredSize().width + gap
                + trailing.getPreferredSize().width + in.right;
        int h = Math.max(controlHeight.getAsInt(),
                Math.max(actions.getPreferredSize().height, trailing.getPreferredSize().height));
        return new Dimension(w, in.top + h + in.bottom);
    }

    @Override
    public void layoutContainer(Container parent) {
        Insets in = parent.getInsets();
        int left = in.left;
        int right = parent.getWidth() - in.right;
        int top = in.top;
        int height = parent.getHeight() - in.top - in.bottom;

        int trailingW = trailing.getPreferredSize().width;
        int trailingX = right - trailingW;
        int actionsW = actions.getPreferredSize().width;

        int pillNatural = pill.getPreferredSize().width;
        int pillMin = Math.min(pill.getMinimumSize().width, pillNatural);
        int ex = editorX.getAsInt();

        int pillW = pillNatural;
        int overPanel = ex - left - gap;
        if (ex > left && overPanel >= pillMin) {
            // Cabe em cima do painel lateral: ocupa esse espaco (sem passar do
            // teto) e a execucao fica alinhada ao editor. Se for menor que o
            // natural, so o esquema encurta — o nome nunca.
            pillW = Math.min(overPanel, Math.max(pillNatural, Math.min(overPanel, maxPillWidth.getAsInt())));
        }
        int actionsX = Math.max(left + pillW + gap, ex);

        // Janela estreita: aproxima a execucao da pilula; ainda sem espaco,
        // encolhe a pilula (nunca abaixo do minimo dela).
        int limit = trailingX - gap;
        if (actionsX + actionsW > limit) {
            actionsX = Math.max(left + pillW + gap, limit - actionsW);
        }
        if (actionsX + actionsW > limit) {
            pillW = Math.max(pillMin, limit - actionsW - gap - left);
            actionsX = left + pillW + gap;
        }

        place(pill, left, pillW, top, height, controlHeight.getAsInt());
        place(actions, actionsX, actionsW, top, height, actions.getPreferredSize().height);
        place(trailing, trailingX, trailingW, top, height, trailing.getPreferredSize().height);
    }

    private static void place(Component c, int x, int w, int top, int available, int prefH) {
        int h = Math.min(prefH, available);
        c.setBounds(x, top + (available - h) / 2, w, h);
    }
}
