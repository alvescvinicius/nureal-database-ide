package com.nureal.ide.execucao;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Varre um script SQL uma unica vez e devolve os intervalos {@code [inicio, fim)}
 * de cada instrucao — o delimitador e as linhas {@code DELIMITER x} ficam de
 * fora dos intervalos. Ignora delimitadores dentro de strings, identificadores
 * entre aspas/crase, comentarios, corpos {@code $tag$...$tag$} e blocos
 * {@code BEGIN ... END} de rotinas, conforme as {@link SqlScriptRules} do banco.
 *
 * <p>Fonte unica para {@link SqlStatementSplitter} (o que e executado) e
 * {@link SqlStatementLocator} (o que o editor destaca), para os dois nunca
 * discordarem sobre onde uma instrucao termina.
 */
public final class SqlScriptScanner {

    private static final Set<String> ROUTINE_KINDS = Set.of("PROCEDURE", "FUNCTION", "TRIGGER", "EVENT");
    private static final Set<String> END_QUALIFIERS = Set.of("IF", "LOOP", "WHILE", "REPEAT");
    /** Quantas palavras do inicio da instrucao bastam para reconhecer um CREATE de rotina (cobre DEFINER, OR REPLACE etc.). */
    private static final int HEAD_WORDS = 8;

    private SqlScriptScanner() {
    }

    /** Intervalos {@code [inicio, fim)} das instrucoes, sem aparar espacos; sempre devolve pelo menos um intervalo. */
    public static List<int[]> segments(String sql, SqlScriptRules rules) {
        List<int[]> out = new ArrayList<>();
        if (sql == null || sql.isEmpty()) {
            out.add(new int[] {0, 0});
            return out;
        }
        SqlScriptRules r = (rules != null) ? rules : SqlScriptRules.DEFAULT;
        int n = sql.length();
        String delimiter = ";";
        int segStart = 0;
        int i = 0;
        // Estado do cabecalho da instrucao corrente (para reconhecer CREATE PROCEDURE etc.).
        int headCount = 0;
        boolean headIsCreate = false;
        boolean routine = false;
        int depth = 0;

        while (i < n) {
            char c = sql.charAt(i);

            if (r.delimiterDirective() && isLineStart(sql, i)) {
                int directiveEnd = matchDelimiterDirective(sql, i);
                if (directiveEnd >= 0) {
                    String newDelimiter = readDelimiterToken(sql, i);
                    if (!sql.substring(segStart, i).isBlank()) {
                        out.add(new int[] {segStart, i});
                    }
                    if (newDelimiter != null && !newDelimiter.isEmpty()) {
                        delimiter = newDelimiter;
                    }
                    i = directiveEnd;
                    segStart = i;
                    headCount = 0;
                    headIsCreate = false;
                    routine = false;
                    depth = 0;
                    continue;
                }
            }

            if (c == '-' && i + 1 < n && sql.charAt(i + 1) == '-' || (c == '#' && r.hashComments())) {
                while (i < n && sql.charAt(i) != '\n') {
                    i++;
                }
                continue;
            }
            if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
                int close = sql.indexOf("*/", i + 2);
                i = (close < 0) ? n : close + 2;
                continue;
            }
            if (c == '\'' || c == '"' || c == '`') {
                i = skipQuoted(sql, i, r.backslashEscapes() && c != '`');
                continue;
            }
            if (c == '$' && r.dollarQuotes()) {
                int tagEnd = dollarTagEnd(sql, i);
                if (tagEnd > 0) {
                    String tag = sql.substring(i, tagEnd);
                    int close = sql.indexOf(tag, tagEnd);
                    i = (close < 0) ? n : close + tag.length();
                    continue;
                }
            }
            if (isWordStart(c) && (i == 0 || !isWordPart(sql.charAt(i - 1)))) {
                int wEnd = i + 1;
                // Um delimitador como "$$" colado na palavra ("END$$") encerra a palavra.
                boolean symbolDelimiter = !Character.isLetterOrDigit(delimiter.charAt(0));
                while (wEnd < n && isWordPart(sql.charAt(wEnd))
                        && !(symbolDelimiter && sql.startsWith(delimiter, wEnd))) {
                    wEnd++;
                }
                if (r.routineBlocks() && (headCount < HEAD_WORDS || routine)) {
                    String word = sql.substring(i, wEnd).toUpperCase(Locale.ROOT);
                    if (headCount < HEAD_WORDS) {
                        if (headCount == 0) {
                            headIsCreate = word.equals("CREATE");
                        } else if (headIsCreate && ROUTINE_KINDS.contains(word)) {
                            routine = true;
                        }
                        headCount++;
                    }
                    if (routine) {
                        if (word.equals("BEGIN") || word.equals("CASE")) {
                            depth++;
                        } else if (word.equals("END") && !END_QUALIFIERS.contains(nextWord(sql, wEnd))) {
                            depth = Math.max(0, depth - 1);
                        }
                    }
                }
                i = wEnd;
                continue;
            }
            if (depth == 0 && sql.startsWith(delimiter, i)) {
                out.add(new int[] {segStart, i});
                i += delimiter.length();
                segStart = i;
                headCount = 0;
                headIsCreate = false;
                routine = false;
                continue;
            }
            i++;
        }
        out.add(new int[] {segStart, n});
        return out;
    }

    private static boolean isLineStart(String sql, int i) {
        int j = i - 1;
        while (j >= 0 && (sql.charAt(j) == ' ' || sql.charAt(j) == '\t')) {
            j--;
        }
        return j < 0 || sql.charAt(j) == '\n';
    }

    /** Fim da linha (exclusive, ja incluindo o {@code \n}) se a linha comecar com {@code DELIMITER <token>}; senao -1. */
    private static int matchDelimiterDirective(String sql, int i) {
        int n = sql.length();
        int k = i;
        while (k < n && (sql.charAt(k) == ' ' || sql.charAt(k) == '\t')) {
            k++;
        }
        String word = "DELIMITER";
        if (!sql.regionMatches(true, k, word, 0, word.length())) {
            return -1;
        }
        int after = k + word.length();
        if (after >= n || !Character.isWhitespace(sql.charAt(after)) || sql.charAt(after) == '\n') {
            return -1;
        }
        int eol = sql.indexOf('\n', after);
        return (eol < 0) ? n : eol + 1;
    }

    private static String readDelimiterToken(String sql, int i) {
        int n = sql.length();
        int k = i;
        while (k < n && Character.isWhitespace(sql.charAt(k))) {
            k++;
        }
        k += "DELIMITER".length();
        while (k < n && (sql.charAt(k) == ' ' || sql.charAt(k) == '\t')) {
            k++;
        }
        int start = k;
        while (k < n && !Character.isWhitespace(sql.charAt(k))) {
            k++;
        }
        return sql.substring(start, k);
    }

    /** Posicao logo apos a aspa de fechamento (ou o fim do texto, se a string nunca fechar). */
    private static int skipQuoted(String sql, int i, boolean backslashEscapes) {
        int n = sql.length();
        char quote = sql.charAt(i);
        int k = i + 1;
        while (k < n) {
            char d = sql.charAt(k);
            if (backslashEscapes && d == '\\' && k + 1 < n) {
                k += 2;
                continue;
            }
            if (d == quote) {
                if (k + 1 < n && sql.charAt(k + 1) == quote) {
                    k += 2;
                    continue;
                }
                return k + 1;
            }
            k++;
        }
        return n;
    }

    /** Fim (exclusive) de uma tag {@code $tag$} comecando em {@code i}, ou -1 se nao for uma (ex.: parametro {@code $1}). */
    private static int dollarTagEnd(String sql, int i) {
        if (i > 0 && isWordPart(sql.charAt(i - 1))) {
            return -1;
        }
        int n = sql.length();
        int k = i + 1;
        if (k < n && sql.charAt(k) == '$') {
            return k + 1;
        }
        if (k >= n || !(Character.isLetter(sql.charAt(k)) || sql.charAt(k) == '_')) {
            return -1;
        }
        while (k < n && (Character.isLetterOrDigit(sql.charAt(k)) || sql.charAt(k) == '_')) {
            k++;
        }
        return (k < n && sql.charAt(k) == '$') ? k + 1 : -1;
    }

    private static String nextWord(String sql, int from) {
        int n = sql.length();
        int k = from;
        while (k < n && Character.isWhitespace(sql.charAt(k))) {
            k++;
        }
        int start = k;
        while (k < n && isWordPart(sql.charAt(k))) {
            k++;
        }
        return sql.substring(start, k).toUpperCase(Locale.ROOT);
    }

    private static boolean isWordStart(char c) {
        return Character.isLetter(c) || c == '_';
    }

    private static boolean isWordPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }
}
