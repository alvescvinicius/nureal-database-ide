package com.nureal.ide.ferramentas.backup;

/**
 * Fonte tabular minima que
 * {@link com.nureal.ide.resultados.exportacao.ExcelExporter} sabe exportar —
 * linhas, colunas, nome de cada coluna e valor de cada celula. Qualquer fonte
 * tabular pode implementar esta interface, nao apenas um modelo de tabela
 * Swing.
 */
public interface TabelaExportavel {

    int linhas();

    int colunas();

    String nomeColuna(int coluna);

    Object valor(int linha, int coluna);
}
