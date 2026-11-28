package com.nureal.ide.execucao;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Decide se uma instrucao pode ser reenviada automaticamente depois que a
 * conexao caiu NO MEIO dela. Reenviar uma leitura nunca muda o banco; ja um
 * INSERT/UPDATE/DELETE pode ter sido aplicado antes da queda — reenviar
 * duplicaria o efeito. Na duvida, responde {@code false}.
 *
 * <p>Nao confundir com a reconexao ANTES de enviar (conexao ociosa que caiu
 * por timeout de firewall): essa e sempre segura e acontece para qualquer
 * instrucao, ver {@code TerminalSessions#acquire}.
 */
public final class SqlRetrySafety {

    private static final Pattern LEADING_COMMENTS = Pattern.compile("^(\\s*(--[^\\n]*(\\n|$)|#[^\\n]*(\\n|$)|/\\*.*?\\*/))*\\s*",
            Pattern.DOTALL);
    private static final Pattern WRITE_WORDS = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|MERGE|REPLACE|INTO|CREATE|ALTER|DROP|TRUNCATE|GRANT|REVOKE|CALL|EXEC|EXECUTE|NEXTVAL|SETVAL)\\b",
            Pattern.CASE_INSENSITIVE);

    private SqlRetrySafety() {
    }

    /** {@code true} se reexecutar {@code sql} depois de uma queda no meio nao pode alterar dados. */
    public static boolean isSafeToRetry(String sql) {
        if (sql == null) {
            return false;
        }
        String s = LEADING_COMMENTS.matcher(sql).replaceFirst("");
        String upper = s.toUpperCase(Locale.ROOT);
        String first = upper.split("[\\s(]", 2)[0];
        switch (first) {
            case "SHOW", "DESC", "DESCRIBE", "USE":
                return true;
            case "SET":
                // SET de variavel de sessao e idempotente; SET TRANSACTION tambem.
                return true;
            case "EXPLAIN":
                return !upper.matches("(?s)EXPLAIN\\s+(\\(.*\\bANALYZE\\b|ANALYZE\\b).*");
            case "SELECT", "WITH", "VALUES", "TABLE":
                // SELECT ... INTO, CTEs que modificam dados (Postgres) e funcoes de sequencia ficam de fora.
                return !WRITE_WORDS.matcher(stripLiterals(s)).find();
            default:
                return false;
        }
    }

    /** Remove o conteudo de strings e identificadores entre aspas, para nao achar "INSERT" dentro de um literal. */
    private static String stripLiterals(String s) {
        StringBuilder out = new StringBuilder(s.length());
        char quote = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                    out.append(c);
                }
                continue;
            }
            if (c == '\'' || c == '"' || c == '`') {
                quote = c;
            }
            out.append(c);
        }
        return out.toString();
    }
}
