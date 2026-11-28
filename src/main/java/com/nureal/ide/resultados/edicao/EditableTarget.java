package com.nureal.ide.resultados.edicao;

import java.util.List;

/**
 * Descreve COMO um resultado pode ser editado direto na grade: a tabela
 * fisica unica de onde ele veio, quais colunas (indices do MODELO, nao da
 * view — ver {@link ResultGrid}) formam a chave primaria (usadas como ANCORA
 * do WHERE em UPDATE/DELETE, sempre com o valor ORIGINAL, mesmo que o usuario
 * tenha editado a propria celula da PK) e quais colunas no total sao
 * editaveis (mapeiam para uma coluna real desta MESMA tabela — expressoes/
 * funcoes/colunas de outra tabela num JOIN ficam de fora).
 *
 * Resolvido por {@code MainWindow#tryEnableEditing}: um resultado so vira
 * "editavel" quando TODAS as colunas com tabela de origem conhecida apontam
 * para a MESMA tabela (SELECT simples, sem JOIN) e essa tabela tem ao menos
 * uma coluna de chave primaria presente no resultado (sem PK nao da pra
 * identificar univocamente qual linha fisica atualizar/excluir).
 */
public final class EditableTarget {

    /** Esquema de origem dos dados — UPDATE/DELETE/INSERT sempre qualificados com ele (ver SqlGridPersistenceEngine). */
    private final String schema;
    private final String table;
    private final List<Integer> primaryKeyColumns;
    private final List<Integer> editableColumns;

    public EditableTarget(String table, List<Integer> primaryKeyColumns, List<Integer> editableColumns) {
        this(null, table, primaryKeyColumns, editableColumns);
    }

    public EditableTarget(String schema, String table, List<Integer> primaryKeyColumns,
            List<Integer> editableColumns) {
        this.schema = (schema == null || schema.isBlank()) ? null : schema;
        this.table = table;
        this.primaryKeyColumns = List.copyOf(primaryKeyColumns);
        this.editableColumns = List.copyOf(editableColumns);
    }

    public String table() {
        return table;
    }

    /** Esquema de origem; {@code null} = esquema padrao da conexao. */
    public String schema() {
        return schema;
    }

    /** Indices (do modelo) das colunas de chave primaria presentes no resultado. */
    List<Integer> primaryKeyColumns() {
        return primaryKeyColumns;
    }

    /** Indices (do modelo) de TODAS as colunas editaveis, incluindo as de PK. */
    List<Integer> editableColumns() {
        return editableColumns;
    }

    boolean isEditableColumn(int modelColumn) {
        return editableColumns.contains(modelColumn);
    }
}
