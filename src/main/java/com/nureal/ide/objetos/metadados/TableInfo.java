package com.nureal.ide.objetos.metadados;

import java.util.List;

/** Uma tabela e suas colunas. */
public record TableInfo(String name, List<ColumnInfo> columns) {
}
