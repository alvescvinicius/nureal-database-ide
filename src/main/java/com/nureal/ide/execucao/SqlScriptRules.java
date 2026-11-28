package com.nureal.ide.execucao;

/**
 * Regras lexicas que mudam de um banco para outro e afetam onde uma
 * instrucao termina: comentario com {@code #}, escape com barra invertida
 * dentro de strings, corpo entre {@code $tag$} (PostgreSQL), diretiva
 * {@code DELIMITER} e blocos {@code BEGIN ... END} de rotinas (MySQL).
 *
 * <p>Usado por {@link SqlScriptScanner}, a unica implementacao de "onde
 * cada instrucao comeca e termina" — tanto a execucao
 * ({@link SqlStatementSplitter}) quanto o editor ({@link SqlStatementLocator})
 * passam por ela, entao o que o editor destaca como "instrucao atual" e
 * exatamente o que sera enviado ao banco.
 */
public record SqlScriptRules(
        boolean hashComments,
        boolean backslashEscapes,
        boolean dollarQuotes,
        boolean delimiterDirective,
        boolean routineBlocks) {

    /** MySQL/MariaDB: {@code #}, barra invertida, DELIMITER e BEGIN...END em CREATE PROCEDURE/FUNCTION/TRIGGER/EVENT. */
    public static final SqlScriptRules MYSQL = new SqlScriptRules(true, true, false, true, true);

    /** PostgreSQL: corpo de funcao entre $$/$tag$; {@code #} e operador (jsonb), nao comentario. */
    public static final SqlScriptRules POSTGRESQL = new SqlScriptRules(false, false, true, false, false);

    /** SQLite: BEGIN...END em CREATE TRIGGER; sem {@code #}. */
    public static final SqlScriptRules SQLITE = new SqlScriptRules(false, false, false, false, true);

    /** Padrao quando o banco ainda nao e conhecido (aba sem conexao): o comportamento historico da IDE. */
    public static final SqlScriptRules DEFAULT = MYSQL;
}
