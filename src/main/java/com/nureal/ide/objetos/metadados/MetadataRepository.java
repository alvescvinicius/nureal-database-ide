package com.nureal.ide.objetos.metadados;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;


/**
 * Leitura da estrutura do banco (schemas/tabelas/colunas/FKs/indices) —
 * extraido de {@link MetadataService} para que outros modulos
 * (autocomplete, assistente de DDL) dependam deste contrato, nao da
 * implementacao concreta ligada a JDBC.
 */
public interface MetadataRepository {

    /** Lista os esquemas (databases) acessiveis ao usuario conectado. */
    List<String> listSchemas(Connection conn) throws SQLException;

    List<SchemaForeignKey> loadSchemaForeignKeys(Connection conn, String schema) throws SQLException;

    Map<String, Set<String>> loadSchemaPrimaryKeys(Connection conn, String schema) throws SQLException;

    SchemaInfo loadSchema(Connection conn, String schema) throws SQLException;

    TableDetails loadTableDetails(Connection conn, String schema, String table) throws SQLException;
}
