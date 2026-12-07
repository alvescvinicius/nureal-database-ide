package com.nureal.ide.execucao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

class SqlErrorLocatorTest {

    private static String slice(String s, int[] r) {
        return s.substring(r[0], r[1]);
    }

    @Test
    void mysqlNearAtLineMarcaDoErroAteOFimDaLinha() {
        String sql = "SELECT *\n  FROM movimentacoes m\n WHERE m.x = 1\n   AMD m.y = 2";
        String msg = "You have an error in your SQL syntax; check the manual that corresponds to your MySQL server "
                + "version for the right syntax to use near 'AMD m.y = 2' at line 4";
        assertEquals("AMD m.y = 2", slice(sql, SqlErrorLocator.locate(sql, msg)));
    }

    @Test
    void mysqlIgnoraDiferencaDeCaixa() {
        String sql = "AND m.descricao_original = 'Transferência'";
        String msg = "... to use near 'AND M.descricao_original = 'Transferência'' at line 1";
        assertEquals(0, SqlErrorLocator.locate(sql, msg)[0]);
    }

    @Test
    void mysqlNearVazioMarcaOFimDaInstrucao() {
        String sql = "SELECT * FROM t WHERE";
        assertEquals("WHERE", slice(sql, SqlErrorLocator.locate(sql, "... near '' at line 1")));
    }

    @Test
    void postgresPosicaoEmPortuguesOuIngles() {
        String sql = "SELECT *\nFORM t";
        assertEquals("FORM t", slice(sql, SqlErrorLocator.locate(sql,
                "ERRO: erro de sintaxe em ou próximo a \"FORM\"\n  Posição: 10")));
        assertEquals("FORM t", slice(sql, SqlErrorLocator.locate(sql,
                "ERROR: syntax error at or near \"FORM\"\n  Position: 10")));
    }

    @Test
    void sqliteNearPalavra() {
        String sql = "SELECT * FORM t";
        assertEquals("FORM", slice(sql, SqlErrorLocator.locate(sql, "[SQLITE_ERROR] SQL error (near \"FORM\": syntax error)")));
    }

    @Test
    void semPosicaoDevolveNull() {
        assertNull(SqlErrorLocator.locate("SELECT * FROM x", "Table 'db.x' doesn't exist"));
    }

    @Test
    void instrucaoQueFalhouNoResultadoCombinado() {
        List<String> statements = List.of("UPDATE a SET x = 1", "AND y = 2");
        QueryResult combined = new QueryResult("Comandos (com erro)", "UPDATE a SET x = 1;\nAND y = 2", null,
                "1. UPDATE — 1 linha(s) afetada(s)\n2. OTHER — Erro: You have an error near 'AND y = 2' at line 1",
                true, 5, 0, null);
        assertEquals(1, SqlErrorLocator.failedStatementIndex(statements, List.of(combined)));
        assertEquals("You have an error near 'AND y = 2' at line 1", SqlErrorLocator.errorMessage(List.of(combined)));
    }

    @Test
    void instrucaoQueFalhouNumSelect() {
        List<String> statements = List.of("SELECT 1", "SELECT * FORM t");
        QueryResult err = new QueryResult("Erro 2", "SELECT * FORM t", null, "Erro: near \"FORM\": syntax error",
                true, 1, 0, null);
        assertEquals(1, SqlErrorLocator.failedStatementIndex(statements, List.of(err)));
    }
}
