package com.nureal.ide.execucao;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Descobre ONDE, dentro do SQL, o banco acusou um erro — para o editor
 * destacar o trecho em vermelho (como o PL/SQL Developer faz). Le o formato
 * de cada banco:
 * <ul>
 * <li>MySQL/MariaDB: {@code ... near 'AND x = 1' at line 3} (texto a partir
 * do erro e linha relativa a instrucao);</li>
 * <li>PostgreSQL: {@code Position: 42} / {@code Posição: 42} (caractere,
 * comecando em 1);</li>
 * <li>SQLite: {@code near "FORM": syntax error}.</li>
 * </ul>
 * Sem posicao reconhecivel, quem chama destaca a instrucao inteira.
 */
public final class SqlErrorLocator {

    private static final Pattern MYSQL_NEAR = Pattern.compile("near '(.*)' at line (\\d+)", Pattern.DOTALL);
    private static final Pattern PG_POSITION = Pattern.compile(
            "(?:Position|Posição|Posicao|Posición|Posizione)\\s*:\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SQLITE_NEAR = Pattern.compile("near \"([^\"]*)\": syntax error");
    private static final Pattern LINE_PREFIX = Pattern.compile("^(\\d+)\\. ");

    private SqlErrorLocator() {
    }

    /**
     * Indice (0..n-1) da instrucao que falhou, ou {@code -1} se nenhuma. A
     * execucao para no primeiro erro (ver {@link SqlExecutionEngine}): SELECT
     * com erro vem num resultado proprio (com o SQL dele); os demais vem
     * numa linha "N. TIPO — Erro: ..." do resultado combinado.
     */
    public static int failedStatementIndex(List<String> statements, List<QueryResult> results) {
        for (QueryResult r : results) {
            if (!r.error()) {
                continue;
            }
            if (r.model() == null && r.message() != null) {
                for (String line : r.message().split("\n")) {
                    Matcher m = LINE_PREFIX.matcher(line);
                    if (m.find() && line.contains("Erro:")) {
                        int n = Integer.parseInt(m.group(1));
                        if (n >= 1 && n <= statements.size()) {
                            return n - 1;
                        }
                    }
                }
            }
            int i = statements.indexOf(r.sql());
            if (i >= 0) {
                return i;
            }
        }
        return -1;
    }

    /** Mensagem de erro do resultado que falhou (para a dica do destaque), ou {@code null}. */
    public static String errorMessage(List<QueryResult> results) {
        for (QueryResult r : results) {
            if (r.error() && r.message() != null) {
                for (String line : r.message().split("\n")) {
                    int at = line.indexOf("Erro:");
                    if (at >= 0) {
                        return line.substring(at + "Erro:".length()).trim();
                    }
                }
                return r.message().trim();
            }
        }
        return null;
    }

    /**
     * Trecho {@code [inicio, fim)} da instrucao apontado pela mensagem de
     * erro, ou {@code null} se a mensagem nao diz onde. O trecho vai do ponto
     * do erro ate o fim daquela linha (no SQLite, so a palavra citada).
     */
    public static int[] locate(String statement, String message) {
        if (statement == null || message == null || statement.isEmpty()) {
            return null;
        }
        Matcher pg = PG_POSITION.matcher(message);
        if (pg.find()) {
            int pos = Integer.parseInt(pg.group(1)) - 1;
            if (pos >= 0 && pos <= statement.length()) {
                return toEndOfLine(statement, Math.min(pos, statement.length() - 1));
            }
        }
        Matcher my = MYSQL_NEAR.matcher(message);
        if (my.find()) {
            return locateMySql(statement, my.group(1), Integer.parseInt(my.group(2)));
        }
        Matcher lite = SQLITE_NEAR.matcher(message);
        if (lite.find() && !lite.group(1).isEmpty()) {
            String token = lite.group(1);
            int at = indexOfWord(statement, token);
            if (at >= 0) {
                return new int[] { at, at + token.length() };
            }
        }
        return null;
    }

    private static int[] locateMySql(String statement, String near, int line) {
        if (near.isEmpty()) {
            // "near '' at line N": a instrucao terminou antes do esperado — marca o ultimo trecho.
            return lastToken(statement);
        }
        int lineStart = 0;
        for (int l = 1; l < line && lineStart >= 0; l++) {
            int nl = statement.indexOf('\n', lineStart);
            lineStart = (nl < 0) ? -1 : nl + 1;
        }
        if (lineStart < 0) {
            lineStart = 0;
        }
        // O MySQL corta o trecho citado (~80 caracteres): procura pelo comeco dele.
        String head = near.length() > 40 ? near.substring(0, 40) : near;
        String lower = statement.toLowerCase(Locale.ROOT);
        String needle = head.toLowerCase(Locale.ROOT);
        int at = lower.indexOf(needle, lineStart);
        if (at < 0) {
            at = lower.indexOf(needle);
        }
        if (at < 0) {
            String firstWord = needle.split("\\s+", 2)[0];
            at = firstWord.isEmpty() ? -1 : lower.indexOf(firstWord, lineStart);
        }
        return (at < 0) ? null : toEndOfLine(statement, at);
    }

    private static int[] toEndOfLine(String s, int start) {
        int end = s.indexOf('\n', start);
        if (end < 0) {
            end = s.length();
        }
        while (end > start && Character.isWhitespace(s.charAt(end - 1))) {
            end--;
        }
        return new int[] { start, Math.max(end, start + 1) };
    }

    private static int[] lastToken(String s) {
        int end = s.length();
        while (end > 0 && Character.isWhitespace(s.charAt(end - 1))) {
            end--;
        }
        int start = end;
        while (start > 0 && !Character.isWhitespace(s.charAt(start - 1))) {
            start--;
        }
        return (end > start) ? new int[] { start, end } : null;
    }

    private static int indexOfWord(String s, String word) {
        Matcher m = Pattern.compile("(?<![\\w])" + Pattern.quote(word) + "(?![\\w])", Pattern.CASE_INSENSITIVE)
                .matcher(s);
        return m.find() ? m.start() : -1;
    }
}
