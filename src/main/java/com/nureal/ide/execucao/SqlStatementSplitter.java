package com.nureal.ide.execucao;

import java.util.ArrayList;
import java.util.List;

/**
 * Divide um texto SQL em varios statements pelo ';', ignorando ';' que estejam
 * dentro de strings ('...', "..."), identificadores com crase (`...`) ou
 * comentarios (-- linha, # linha, /* bloco *&#47;).
 *
 * Suficiente para o caso comum de executar varios SELECT/DML de uma vez.
 */
public final class SqlStatementSplitter {

    private SqlStatementSplitter() {
    }

    public static List<String> split(String sql) {
        return split(sql, SqlScriptRules.DEFAULT);
    }

    /**
     * Divide {@code sql} em instrucoes conforme as regras lexicas do banco
     * (ver {@link SqlScriptRules}): entende {@code DELIMITER}, corpos
     * {@code $$...$$} e blocos {@code BEGIN ... END} de rotinas, alem de
     * strings e comentarios. Instrucoes vazias sao descartadas; o
     * delimitador nunca faz parte do texto devolvido.
     */
    public static List<String> split(String sql, SqlScriptRules rules) {
        List<String> out = new ArrayList<>();
        if (sql == null) {
            return out;
        }
        for (int[] seg : SqlScriptScanner.segments(sql, rules)) {
            String s = sql.substring(seg[0], seg[1]).trim();
            if (!s.isEmpty() && !isOnlyComments(s, rules)) {
                out.add(s);
            }
        }
        return out;
    }

    /** {@code true} se o trecho so tiver comentarios — nao vale como instrucao (o banco recusaria "query vazia"). */
    private static boolean isOnlyComments(String s, SqlScriptRules rules) {
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
            } else if (c == '-' && i + 1 < n && s.charAt(i + 1) == '-' || (c == '#' && rules != null && rules.hashComments())) {
                int eol = s.indexOf('\n', i);
                i = (eol < 0) ? n : eol + 1;
            } else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                int close = s.indexOf("*/", i + 2);
                i = (close < 0) ? n : close + 2;
            } else {
                return false;
            }
        }
        return true;
    }
}
