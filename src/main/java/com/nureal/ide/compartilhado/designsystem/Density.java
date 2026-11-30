package com.nureal.ide.compartilhado.designsystem;

/**
 * Densidade da interface: normal ou COMPACTA ("modo compacto", pensado para
 * notebooks). Ponto UNICO que todas as faixas da janela consultam para saber
 * quanto espaco usar — barra de ferramentas, abas, barra do editor, filtro e
 * rodape da grade, rail lateral, respiros entre paineis.
 *
 * <p>A regra do modo compacto e reduzir a CHROME (barras, abas, respiros) e
 * preservar o CONTEUDO legivel. A versao anterior multiplicava todo tamanho
 * por 0,6: linhas de 22 px viravam 13 px (menores que a propria fonte), o
 * cabecalho da grade, os botoes da barra e ate os popups encolhiam 40% —
 * enquanto abas, barra do editor, filtro e rodape da grade, que sao a maior
 * parte do espaco perdido, nao mudavam nada.
 *
 * <p>Os valores daqui sao "antes do zoom": quem desenha ainda aplica o zoom
 * da interface por cima (ver {@code MainWindow#scaledPx}).
 */
public final class Density {

    /** Menor altura de linha (grade/arvore/listas) aceita no modo compacto: abaixo disso a fonte padrao encosta nas bordas. */
    private static final int MIN_COMPACT_ROW_PX = 18;

    private static volatile boolean compact;

    private Density() {
    }

    public static boolean isCompact() {
        return compact;
    }

    /** Definido pela janela principal ao carregar as preferencias e ao alternar o modo. */
    public static void setCompact(boolean value) {
        compact = value;
    }

    /** {@code normal} ou {@code compactValue}, conforme a densidade atual. */
    public static int pick(int normal, int compactValue) {
        return compact ? compactValue : normal;
    }

    /**
     * Altura de linha (antes do zoom) para o espacamento escolhido pelo
     * usuario: no modo compacto, ~15% menor, nunca abaixo de
     * {@link #MIN_COMPACT_ROW_PX} — mais linhas na tela sem a fonte ficar
     * espremida.
     */
    public static int row(int basePx) {
        if (!compact) {
            return basePx;
        }
        return Math.max(Math.min(basePx, MIN_COMPACT_ROW_PX), Math.round(basePx * 0.85f));
    }
}
