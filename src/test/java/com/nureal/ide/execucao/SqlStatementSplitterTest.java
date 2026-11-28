package com.nureal.ide.execucao;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Divisao de scripts por dialeto — mesma fonte usada pela execucao e pelo editor (ver {@link SqlScriptScanner}). */
class SqlStatementSplitterTest {

    private static final SqlScriptRules MYSQL = SqlScriptRules.MYSQL;
    private static final SqlScriptRules PG = SqlScriptRules.POSTGRESQL;

    @Test
    void dividePorPontoEVirgulaIgnorandoStrings() {
        assertEquals(List.of("select ';'", "select 2"), SqlStatementSplitter.split("select ';' ; select 2", MYSQL));
    }

    @Test
    void entendeDiretivaDelimiter() {
        String script = "DELIMITER //\nCREATE PROCEDURE p() BEGIN SELECT 1; SELECT 2; END//\nDELIMITER ;\nCALL p();";
        assertEquals(List.of("CREATE PROCEDURE p() BEGIN SELECT 1; SELECT 2; END", "CALL p()"),
                SqlStatementSplitter.split(script, MYSQL));
    }

    @Test
    void delimiterSimbolicoColadoNoEnd() {
        String script = "DELIMITER $$\nCREATE PROCEDURE p() BEGIN SELECT 1; END$$\nDELIMITER ;\n";
        assertEquals(List.of("CREATE PROCEDURE p() BEGIN SELECT 1; END"), SqlStatementSplitter.split(script, MYSQL));
    }

    @Test
    void rotinaSemDelimiterMantemBlocoBeginEnd() {
        String script = "CREATE PROCEDURE p()\nBEGIN\n  IF 1 THEN SELECT 1; END IF;\n  SELECT CASE WHEN 1 THEN 2 END;\nEND;\nSELECT 3;";
        List<String> out = SqlStatementSplitter.split(script, MYSQL);
        assertEquals(2, out.size());
        assertEquals("SELECT 3", out.get(1));
    }

    @Test
    void beginDeTransacaoNaoAbreBloco() {
        assertEquals(List.of("BEGIN", "update t set a=1", "COMMIT"),
                SqlStatementSplitter.split("BEGIN; update t set a=1; COMMIT;", MYSQL));
    }

    @Test
    void corpoDollarQuotedDoPostgres() {
        String script = "CREATE FUNCTION f() RETURNS int AS $$ BEGIN RETURN 1; END; $$ LANGUAGE plpgsql; select f();";
        assertEquals(List.of("CREATE FUNCTION f() RETURNS int AS $$ BEGIN RETURN 1; END; $$ LANGUAGE plpgsql",
                "select f()"), SqlStatementSplitter.split(script, PG));
    }

    @Test
    void cerquilhaEOperadorNoPostgresEComentarioNoMysql() {
        assertEquals(List.of("select j #> '{a}' from t", "select 2"),
                SqlStatementSplitter.split("select j #> '{a}' from t; select 2", PG));
        assertEquals(List.of("select 1 # c;omentario", "select 2"),
                SqlStatementSplitter.split("select 1 # c;omentario\n; select 2", MYSQL));
    }

    @Test
    void trechoSoComComentarioNaoViraInstrucao() {
        assertEquals(List.of("select 1"), SqlStatementSplitter.split("select 1; -- fim\n", MYSQL));
    }

    @Test
    void locatorConcordaComOSplitter() {
        String script = "DELIMITER $$\nCREATE PROCEDURE p() BEGIN SELECT 1; END$$\nDELIMITER ;\n";
        int[] b = SqlStatementLocator.boundsAt(script, script.indexOf("SELECT"), MYSQL);
        assertEquals("CREATE PROCEDURE p() BEGIN SELECT 1; END", script.substring(b[0], b[1]));
        assertArrayEquals(new int[] {0, 8}, SqlStatementLocator.boundsAt("select 1;\n\nselect 2;", 9, MYSQL));
    }
}
