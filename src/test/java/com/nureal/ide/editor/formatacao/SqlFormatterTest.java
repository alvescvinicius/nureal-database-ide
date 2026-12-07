package com.nureal.ide.editor.formatacao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Testes do formatador de SQL — classe pura (entrada -&gt; saida, sem
 * Swing/JDBC). Os textos esperados abaixo foram conferidos rodando o
 * proprio {@link SqlFormatter} (nao sao "achismo"): qualquer mudanca de
 * comportamento no formatador precisa atualizar este teste de proposito,
 * o que serve como rede de seguranca contra regressoes acidentais de
 * espacamento/alinhamento.
 */
class SqlFormatterTest {

    @Test
    void nuloRetornaVazio() {
        assertEquals("", new SqlFormatter().format(null));
    }

    @Test
    void vazioOuEmBrancoRetornaOMesmoTexto() {
        assertEquals("   ", new SqlFormatter().format("   "));
    }

    @Test
    void styleRiverAlinhaClausulasADireitaEMaiusculiza() {
        String out = new SqlFormatter().format(
                "select id, name from users where id = 1 and active = 1");
        String expected = String.join("\n",
                "SELECT id,",
                "       name",
                "  FROM users",
                " WHERE id = 1",
                "   AND active = 1");
        assertEquals(expected, out);
    }

    @Test
    void styleStandardQuebraSoClausulasDeLista() {
        SqlFormatter fmt = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.STANDARD, false);
        String out = fmt.format("select id, name from users where id = 1");
        String expected = String.join("\n",
                "SELECT",
                "    id,",
                "    name",
                "FROM users",
                "WHERE id = 1");
        assertEquals(expected, out);
    }

    @Test
    void styleCommaFirstColocaVirgulaNoInicioDaLinha() {
        SqlFormatter fmt = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.COMMA_FIRST, false);
        String out = fmt.format("select id, name, email from users");
        String expected = String.join("\n",
                "SELECT",
                "      id",
                "    , name",
                "    , email",
                "FROM users");
        assertEquals(expected, out);
    }

    @Test
    void keywordCaseLowerForcaMinusculas() {
        SqlFormatter fmt = new SqlFormatter(SqlFormatter.KeywordCase.LOWER, SqlFormatter.Style.RIVER, false);
        String out = fmt.format("SELECT id FROM users WHERE id = 1");
        String expected = String.join("\n",
                "select id",
                "  from users",
                " where id = 1");
        assertEquals(expected, out);
    }

    @Test
    void keywordCasePreservePreservaCaixaOriginal() {
        SqlFormatter fmt = new SqlFormatter(SqlFormatter.KeywordCase.PRESERVE, SqlFormatter.Style.RIVER, false);
        String out = fmt.format("Select id From users");
        String expected = String.join("\n",
                "Select id",
                "  From users");
        assertEquals(expected, out);
    }

    @Test
    void conteudoDeStringLiteralNuncaEAlteradoMesmoParecendoComPalavraChave() {
        String out = new SqlFormatter().format("select 'select from where' as texto from dual");
        // O literal deve aparecer intacto (minusculo, aspas simples) mesmo
        // com o preset UPPER ligado para o resto da instrucao.
        assertTrue(out.contains("'select from where'"));
        String expected = String.join("\n",
                "SELECT 'select from where' AS texto",
                "  FROM dual");
        assertEquals(expected, out);
    }

    // ---------- Regra da maioria para caixa de alias ----------

    @Test
    void aliasDeTabelaSegueAMaioriaDeCaixaEPropagaParaReferenciasQualificadas() {
        SqlFormatter fmt = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.STANDARD, false);
        // Alias "p" foi escrito minusculo, "C" e "D" maiusculos: maioria (2x1)
        // e maiuscula, entao "p" vira "P" — tanto na definicao (FROM) quanto
        // em toda referencia qualificada "p.coluna" (inclusive no SELECT e no
        // WHERE, longe de onde o alias foi definido).
        String out = fmt.format(
                "select p.nome, C.email, D.total from pedidos p, clientes C, detalhes D where p.cliente_id = C.id");
        assertTrue(out.contains("pedidos P"), out);
        assertTrue(out.contains("clientes C"), out);
        assertTrue(out.contains("detalhes D"), out);
        assertTrue(out.contains("P.nome"), out);
        assertTrue(out.contains("C.email"), out);
        assertTrue(out.contains("D.total"), out);
        assertTrue(out.contains("P.cliente_id"), out);
        assertTrue(out.contains("C.id"), out);
    }

    @Test
    void semMaioriaClaraDeCaixaDeAliasMantemComoFoiEscrito() {
        SqlFormatter fmt = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.STANDARD, false);
        // Um alias minusculo ("p") e um maiusculo ("C"): empate (1x1), entao
        // nada e reescrito — evita "inventar" uma preferencia que o usuario
        // nao demonstrou na maioria das vezes que escreveu.
        String out = fmt.format("select p.nome, C.email from pedidos p, clientes C where p.id = C.id");
        assertTrue(out.contains("pedidos p"), out);
        assertTrue(out.contains("clientes C"), out);
        assertTrue(out.contains("p.id"), out);
        assertTrue(out.contains("C.id"), out);
    }

    @Test
    void aliasComAsSeguemAMesmaRegraDeMaioriaIncluindoAliasDeColuna() {
        SqlFormatter fmt = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.STANDARD, false);
        // "Alpha" tem caixa mista (nao vota), "BETA" e maiuscula (1 voto),
        // "prod" e "cat" sao minusculas (2 votos): maioria minuscula, entao
        // TODOS os alias (inclusive o de caixa mista e o maiusculo) viram
        // minusculo.
        String out = fmt.format(
                "select col1 AS Alpha, col2 * 1.1 AS BETA from produtos AS prod, categorias AS cat");
        assertTrue(out.contains("AS alpha"), out);
        assertTrue(out.contains("AS beta"), out);
        assertTrue(out.contains("AS prod"), out);
        assertTrue(out.contains("AS cat"), out);
    }

    @Test
    void identificadorEntreCrasesNuncaTemACaixaAlterada() {
        SqlFormatter fmt = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.STANDARD, false);
        // Alias entre crases e sinal de que o usuario quer preservar o nome
        // exatamente como escreveu — nunca deve virar voto nem ser reescrito,
        // mesmo se todo o resto da instrucao apontar pra maioria diferente.
        String out = fmt.format(
                "select p.nome, C.email, D.total from pedidos p, clientes C, detalhes `D` where p.id = C.id");
        assertTrue(out.contains("`D`"), out);
    }

    // ---------- Novos estilos ----------

    private static String fmt(SqlFormatter.Style style, String sql) {
        return new SqlFormatter(SqlFormatter.KeywordCase.UPPER, style, false).format(sql);
    }

    @Test
    void styleCompactDeixaCadaInstrucaoEmUmaLinha() {
        String out = fmt(SqlFormatter.Style.COMPACT,
                "select id,\n   name from users u\n join t on t.id = u.id where id = 1 and x = 2; delete from t");
        String expected = String.join("\n",
                "SELECT id, name FROM users u JOIN t ON t.id = u.id WHERE id = 1 AND x = 2;",
                "DELETE FROM t");
        assertEquals(expected, out);
    }

    @Test
    void styleClausesQuebraSoNasClausulas() {
        String out = fmt(SqlFormatter.Style.CLAUSES,
                "select id, name from users u inner join t on t.id = u.id and t.ok = 1 where id = 1 and x = 2 order by id, name");
        String expected = String.join("\n",
                "SELECT id, name",
                "FROM users u",
                "INNER JOIN t ON t.id = u.id AND t.ok = 1",
                "WHERE id = 1 AND x = 2",
                "ORDER BY id, name");
        assertEquals(expected, out);
    }

    @Test
    void styleAlignedAlinhaConteudoNaMesmaColuna() {
        String out = fmt(SqlFormatter.Style.ALIGNED,
                "select id, name from users where id = 1 and active = 1 order by name");
        String expected = String.join("\n",
                "SELECT   id,",
                "         name",
                "FROM     users",
                "WHERE    id = 1",
                "AND      active = 1",
                "ORDER BY name");
        assertEquals(expected, out);
    }

    @Test
    void distinctFicaNaLinhaDoSelectNoStandard() {
        String out = fmt(SqlFormatter.Style.STANDARD, "select distinct id, name from users");
        String expected = String.join("\n",
                "SELECT DISTINCT",
                "    id,",
                "    name",
                "FROM users");
        assertEquals(expected, out);
    }

    @Test
    void recuoDeDoisEspacos() {
        String out = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.STANDARD, false, 2)
                .format("select id, name from users");
        String expected = String.join("\n",
                "SELECT",
                "  id,",
                "  name",
                "FROM users");
        assertEquals(expected, out);
    }

    @Test
    void comentarioDeLinhaNoCompactNaoEngoleORestoDaInstrucao() {
        String out = fmt(SqlFormatter.Style.COMPACT, "select id -- chave\nfrom users");
        assertEquals("SELECT id -- chave\nFROM users", out);
    }

    @Test
    void subconsultaNoFromSegueOEstiloRiver() {
        String out = new SqlFormatter().format(
                "select * from (select ticker, sum(valor) total from movimentacoes where categoria = 'COMPRA' group by ticker) c join (select ticker from ativos where ativo = 1 and tipo = 'FII') a on a.ticker = c.ticker");
        String expected = String.join("\n",
                "SELECT *",
                "  FROM (SELECT ticker,",
                "               SUM(valor) total",
                "          FROM movimentacoes",
                "         WHERE categoria = 'COMPRA'",
                "      GROUP BY ticker) c",
                "       JOIN (SELECT ticker",
                "               FROM ativos",
                "              WHERE ativo = 1",
                "                AND tipo = 'FII') a ON a.ticker = c.ticker");
        assertEquals(expected, out);
    }

    @Test
    void subconsultaNoInViraBlocoNoStandard() {
        String out = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.STANDARD, false).format(
                "select id from t where x in (select ticker from ativos where tipo = 'FII' and ativo = 1)");
        String expected = String.join("\n",
                "SELECT",
                "    id",
                "FROM t",
                "WHERE x IN (",
                "    SELECT",
                "        ticker",
                "    FROM ativos",
                "    WHERE tipo = 'FII'",
                "        AND ativo = 1",
                ")");
        assertEquals(expected, out);
    }

    @Test
    void subconsultaCurtaContinuaEmLinha() {
        assertEquals("SELECT *\n  FROM t\n WHERE id = (SELECT MAX(id) FROM t)",
                new SqlFormatter().format("select * from t where id = (select max(id) from t)"));
    }

    @Test
    void compactoNaoQuebraSubconsulta() {
        String sql = "select * from (select a, b, c, d, e, f from tabela_grande where x = 1 and y = 2) z";
        assertEquals("SELECT * FROM (SELECT a, b, c, d, e, f FROM tabela_grande WHERE x = 1 AND y = 2) z",
                new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.COMPACT, false).format(sql));
    }

    private static final String CASE_SQL = "select ticker, sum(case when categoria = 'COMPRA' then quantidade "
            + "when categoria = 'VENDA' then - quantidade else 0 end) as qtd from movimentacoes group by ticker";

    @Test
    void caseLongoViraBlocoAlinhadoNoRiver() {
        String expected = String.join("\n",
                "  SELECT ticker,",
                "         SUM(CASE WHEN categoria = 'COMPRA' THEN quantidade",
                "                  WHEN categoria = 'VENDA' THEN -quantidade",
                "                  ELSE 0",
                "             END) AS qtd",
                "    FROM movimentacoes",
                "GROUP BY ticker");
        assertEquals(expected, new SqlFormatter().format(CASE_SQL));
    }

    @Test
    void caseLongoViraBlocoIndentadoNoStandard() {
        String expected = String.join("\n",
                "SELECT",
                "    ticker,",
                "    SUM(CASE",
                "            WHEN categoria = 'COMPRA' THEN quantidade",
                "            WHEN categoria = 'VENDA' THEN -quantidade",
                "            ELSE 0",
                "        END) AS qtd",
                "FROM movimentacoes",
                "GROUP BY",
                "    ticker");
        assertEquals(expected,
                new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.STANDARD, false).format(CASE_SQL));
    }

    @Test
    void caseComCondicaoEmVariasLinhasDesceOThen() {
        String out = new SqlFormatter().format("select case when sum(case when a = 1 then x when a = 2 then - x "
                + "else 0 end) <> 0 then 1 else 0 end flag from t");
        String expected = String.join("\n",
                "SELECT CASE WHEN SUM(CASE WHEN a = 1 THEN x",
                "                          WHEN a = 2 THEN -x",
                "                          ELSE 0",
                "                     END) <> 0",
                "            THEN 1",
                "            ELSE 0",
                "       END flag",
                "  FROM t");
        assertEquals(expected, out);
    }

    @Test
    void caseCurtoContinuaEmLinha() {
        assertEquals("SELECT CASE status WHEN 1 THEN 'A' ELSE 'I' END st\n  FROM t",
                new SqlFormatter().format("select case status when 1 then 'A' else 'I' end st from t"));
    }

    @Test
    void menosUnarioFicaColadoEBinarioSeparado() {
        assertEquals("SELECT -x,\n       a - b,\n       (-1) * c\n  FROM t",
                new SqlFormatter().format("select - x, a - b, ( - 1) * c from t"));
    }

    @Test
    void clausesQuebraItensQuandoAListaTemBloco() {
        String out = new SqlFormatter(SqlFormatter.KeywordCase.UPPER, SqlFormatter.Style.CLAUSES, false).format(CASE_SQL);
        String expected = String.join("\n",
                "SELECT ticker,",
                "       SUM(CASE",
                "               WHEN categoria = 'COMPRA' THEN quantidade",
                "               WHEN categoria = 'VENDA' THEN -quantidade",
                "               ELSE 0",
                "           END) AS qtd",
                "FROM movimentacoes",
                "GROUP BY ticker");
        assertEquals(expected, out);
    }
}
