package com.nureal.ide.editor.formatacao;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Formatador (beautifier) de SQL com 6 presets de estilo, do mais compacto
 * ao mais classico:
 *
 *  - COMPACT: cada instrucao em uma unica linha (espacos normalizados) —
 *    bom para logs, codigo de aplicacao e colar em chats.
 *  - CLAUSES: uma clausula por linha (SELECT, FROM, JOIN, WHERE...), com
 *    listas e condicoes AND/OR na mesma linha da clausula.
 *  - STANDARD (o mais usado no mercado — DataGrip, DBeaver, pgAdmin):
 *    clausulas de lista (SELECT, GROUP/ORDER BY, SET, VALUES, RETURNING)
 *    ficam sozinhas na linha com cada item indentado embaixo; clausulas de
 *    valor unico (FROM, JOIN, WHERE, LIMIT...) mantem o 1o valor/condicao
 *    na mesma linha da palavra-chave.
 *  - COMMA_FIRST (virgulas na frente): em listas (SELECT, GROUP/ORDER BY,
 *    SET), a virgula fica no inicio da linha seguinte, antes do campo.
 *  - ALIGNED (tabulado): palavras-chave alinhadas a esquerda e conteudo
 *    sempre comecando na mesma coluna (estilo SSMS / guias de estilo SQL).
 *  - RIVER: clausulas alinhadas a direita, formando uma "coluna invisivel"
 *    onde o conteudo comeca (estilo classico de ferramentas como PL/SQL
 *    Developer / Toad).
 *
 * O recuo (2 ou 4 espacos, padrao 4) e configuravel.
 *
 * Tambem suporta indentacao opcional de chamadas JSON_OBJECT/JSON_ARRAY com
 * varios pares chave/valor (nao quebra chamadas simples de 1 par), e
 * formata operadores JSON (-&gt;, -&gt;&gt;) sem espacos ao redor, como e
 * costume em PostgreSQL/MySQL.
 *
 * Conteudo de strings, identificadores entre crases/aspas e comentarios e
 * preservado integralmente (nunca alteramos a caixa nem o conteudo). A
 * formatacao de quebra acontece no nivel 0 de parenteses (exceto dentro de
 * chamadas JSON marcadas para quebra) e em SUBCONSULTAS — {@code (SELECT ...)}
 * e {@code (WITH ...)} em FROM/JOIN, IN, EXISTS, CTEs etc. sao formatadas
 * recursivamente com o MESMO estilo escolhido (antes ficavam numa linha so):
 * nos estilos RIVER/ALIGNED a subconsulta comeca logo apos o "(" e as
 * linhas seguintes alinham nessa coluna (estilo PL/SQL Developer/Toad); nos
 * demais vira um bloco indentado entre "(" e ")" (estilo DataGrip/DBeaver).
 * Subconsultas curtas (ate {@link #INLINE_SUBQUERY_MAX} caracteres) e o
 * estilo COMPACT continuam em linha. Dentro de funcoes e listas IN de
 * valores o conteudo fica em linha.
 *
 * Expressoes {@code CASE ... END} (em qualquer lugar: lista do SELECT, dentro
 * de {@code SUM(...)}, WHERE, ORDER BY, aninhadas umas nas outras) tambem
 * seguem o estilo: as de um so WHEN e curtas ficam em linha; as de varios
 * WHEN, longas, ou com CASE/subconsulta dentro, viram bloco — nos estilos RIVER/ALIGNED o 1o WHEN fica na linha do
 * CASE e os seguintes alinham embaixo dele (estilo PL/SQL Developer); nos
 * demais, WHEN/ELSE indentados embaixo do CASE. END sempre alinhado ao CASE;
 * THEN desce para a linha de baixo quando a condicao ocupa varias linhas ou a
 * linha passaria de {@link #MAX_LINE}. Sinal de menos unario fica colado ao
 * valor ({@code THEN -quantidade}).
 *
 * Alias de tabela (FROM/JOIN/UPDATE, com ou sem AS) e de coluna (AS, em
 * SELECT/RETURNING) tem a caixa normalizada pela REGRA DA MAIORIA: cada
 * instrucao formatada conta quantos alias o usuario escreveu todo maiusculo
 * vs. todo minusculo e, havendo maioria clara, reescreve TODOS os alias
 * (inclusive os de caixa mista) para essa caixa — alias de tabela tambem
 * propaga a normalizacao para toda referencia qualificada "alias.coluna" no
 * resto da instrucao, mesmo longe de onde foram definidos (protege contra o
 * MySQL enxergar "p" e "P" como alias diferentes dentro da mesma query).
 * Identificadores entre crases/aspas nunca entram nessa conta nem sao
 * alterados — ver {@link #format(String)} / metodo privado normalizeAliasCase.
 */
public final class SqlFormatter {

    public enum KeywordCase { UPPER, LOWER, PRESERVE }

    /** Presets de estilo, na ordem do mais compacto ao mais classico. */
    public enum Style { COMPACT, CLAUSES, STANDARD, COMMA_FIRST, ALIGNED, RIVER }

    public static final int DEFAULT_INDENT = 4;

    /** Subconsulta que cabe em ate tantos caracteres numa linha fica em linha (ex.: {@code (SELECT MAX(id) FROM t)}). */
    static final int INLINE_SUBQUERY_MAX = 50;

    /** CASE de um so WHEN (sem CASE/subconsulta dentro) que cabe em ate tantos caracteres fica em linha. */
    static final int INLINE_CASE_MAX = 60;

    /** Largura de linha considerada "longa demais": CASE que passaria disso quebra em bloco, THEN desce de linha. */
    static final int MAX_LINE = 120;

    private final KeywordCase keywordCase;
    private final Style style;
    private final boolean indentJson;
    private final int indentWidth;

    public SqlFormatter() {
        this(KeywordCase.UPPER, Style.RIVER, false);
    }

    public SqlFormatter(KeywordCase keywordCase) {
        this(keywordCase, Style.RIVER, false);
    }

    public SqlFormatter(KeywordCase keywordCase, Style style, boolean indentJson) {
        this(keywordCase, style, indentJson, DEFAULT_INDENT);
    }

    public SqlFormatter(KeywordCase keywordCase, Style style, boolean indentJson, int indentWidth) {
        this.keywordCase = (keywordCase == null) ? KeywordCase.UPPER : keywordCase;
        this.style = (style == null) ? Style.RIVER : style;
        this.indentJson = indentJson;
        this.indentWidth = Math.max(1, Math.min(8, indentWidth));
    }

    public String format(String sql) {
        if (sql == null || sql.isBlank()) {
            return sql == null ? "" : sql;
        }
        List<Tok> tokens = tokenize(sql);
        tokens = normalizeAliasCase(tokens);
        // No COMPACT nada quebra linha — nem as chamadas JSON.
        Set<Integer> jsonBreaks = computeJsonBreakPositions(tokens, indentJson && style != Style.COMPACT);
        return new Run(keywordCase, style, jsonBreaks, indentWidth, indentJson).run(tokens);
    }

    // ================= Tokenizer =================

    private enum T { WORD, STRING, QUOTED, NUMBER, LINE_COMMENT, BLOCK_COMMENT, PUNCT }

    private record Tok(T type, String text) {
    }

    private static List<Tok> tokenize(String s) {
        List<Tok> out = new ArrayList<>();
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            // comentario de linha: -- ...  ou  # ...
            if ((c == '-' && i + 1 < n && s.charAt(i + 1) == '-') || c == '#') {
                int j = i;
                while (j < n && s.charAt(j) != '\n') {
                    j++;
                }
                out.add(new Tok(T.LINE_COMMENT, stripTrailing(s.substring(i, j))));
                i = j;
                continue;
            }
            // comentario de bloco
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
                int j = i + 2;
                while (j + 1 < n && !(s.charAt(j) == '*' && s.charAt(j + 1) == '/')) {
                    j++;
                }
                j = (j + 1 < n) ? j + 2 : n;
                out.add(new Tok(T.BLOCK_COMMENT, s.substring(i, j)));
                i = j;
                continue;
            }
            // string literal '...'
            if (c == '\'') {
                int j = i + 1;
                while (j < n) {
                    char d = s.charAt(j);
                    if (d == '\\') {
                        j += 2;
                        continue;
                    }
                    if (d == '\'') {
                        if (j + 1 < n && s.charAt(j + 1) == '\'') {
                            j += 2;
                            continue;
                        }
                        j++;
                        break;
                    }
                    j++;
                }
                out.add(new Tok(T.STRING, s.substring(i, Math.min(j, n))));
                i = j;
                continue;
            }
            // identificador entre crases ou aspas
            if (c == '`' || c == '"') {
                char q = c;
                int j = i + 1;
                while (j < n) {
                    char d = s.charAt(j);
                    if (d == q) {
                        if (j + 1 < n && s.charAt(j + 1) == q) {
                            j += 2;
                            continue;
                        }
                        j++;
                        break;
                    }
                    j++;
                }
                out.add(new Tok(T.QUOTED, s.substring(i, Math.min(j, n))));
                i = j;
                continue;
            }
            // numero
            if (Character.isDigit(c)
                    || (c == '.' && i + 1 < n && Character.isDigit(s.charAt(i + 1)))) {
                int j = i;
                while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.')) {
                    j++;
                }
                out.add(new Tok(T.NUMBER, s.substring(i, j)));
                i = j;
                continue;
            }
            // identificador / palavra-chave
            if (isIdentStart(c)) {
                int j = i;
                while (j < n && isIdentPart(s.charAt(j))) {
                    j++;
                }
                out.add(new Tok(T.WORD, s.substring(i, j)));
                i = j;
                continue;
            }
            // operadores de dois/tres caracteres
            if (i + 1 < n) {
                String two = s.substring(i, i + 2);
                if (two.equals("->") && i + 2 < n && s.charAt(i + 2) == '>') {
                    out.add(new Tok(T.PUNCT, "->>"));
                    i += 3;
                    continue;
                }
                if (Set.of("<=", ">=", "<>", "!=", ":=", "||", "->", "&&").contains(two)) {
                    out.add(new Tok(T.PUNCT, two));
                    i += 2;
                    continue;
                }
            }
            out.add(new Tok(T.PUNCT, String.valueOf(c)));
            i++;
        }
        return out;
    }

    private static boolean isIdentStart(char c) {
        return Character.isLetter(c) || c == '_' || c == '@' || c == '$';
    }

    private static boolean isIdentPart(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '@' || c == '$';
    }

    private static String stripTrailing(String s) {
        int end = s.length();
        while (end > 0 && Character.isWhitespace(s.charAt(end - 1))) {
            end--;
        }
        return s.substring(0, end);
    }

    // ================= Conjuntos de palavras =================

    /** Clausulas que iniciam uma nova linha (nivel 0). */
    private static final Set<String> CLAUSE_STARTERS = Set.of(
            "select", "from", "where", "group", "order", "having", "limit",
            "offset", "union", "intersect", "except", "insert", "update",
            "delete", "set", "values", "returning");

    /** Clausulas cujo conteudo e uma lista separada por virgulas (afeta STANDARD/COMMA_FIRST). */
    private static final Set<String> LIST_CLAUSES = Set.of("select", "set", "values", "returning");

    /** Operadores de conjunto: no ALIGNED ficam na margem, sem empurrar o ALL/DISTINCT. */
    private static final Set<String> SET_OPERATORS = Set.of("union", "intersect", "except");

    /** Palavras que iniciam (ou continuam) um JOIN. */
    private static final Set<String> JOIN_WORDS = Set.of(
            "join", "inner", "left", "right", "full", "cross", "outer",
            "natural", "straight_join");

    /** Modificadores que ficam na mesma linha do SELECT. */
    private static final Set<String> SELECT_MODIFIERS = Set.of(
            "distinct", "distinctrow", "all", "sql_calc_found_rows", "high_priority");

    /** Funcoes JSON cujas chamadas com varios pares podem ser quebradas em linhas. */
    private static final Set<String> JSON_AGG_FUNCS = Set.of(
            "json_object", "json_array", "json_objectagg", "json_arrayagg");

    /** Palavras depois das quais um +/- e sinal (unario), nao operacao. */
    private static final Set<String> UNARY_AFTER_WORDS = Set.of(
            "select", "where", "and", "or", "not", "then", "else", "when", "case", "return", "returning",
            "between", "having", "on", "set", "values", "limit", "offset", "like", "in", "is", "by");

    /** Operadores que ficam "colados" ao que vem antes/depois (sem espaco), como "." */
    private static final Set<String> TIGHT_OPERATORS = Set.of("->>", "->");

    private static final Set<String> KEYWORDS = Set.copyOf(List.of(
            // clausulas e estrutura
            "select", "from", "where", "group", "by", "order", "having", "limit",
            "offset", "union", "intersect", "except", "all", "distinct", "distinctrow",
            "insert", "into", "update", "delete", "set", "values", "returning", "as",
            "on", "using", "join", "inner", "left", "right", "full", "cross", "outer",
            "natural", "straight_join", "and", "or", "not", "in", "is", "null", "like",
            "rlike", "regexp", "between", "exists", "case", "when", "then", "else",
            "end", "asc", "desc", "with", "recursive", "default", "primary", "key",
            "foreign", "references", "unique", "index", "constraint", "create", "alter",
            "drop", "table", "view", "database", "schema", "add", "column", "modify",
            "change", "rename", "to", "if", "replace", "ignore", "duplicate", "cascade",
            "restrict", "begin", "commit", "rollback", "start", "transaction", "truncate",
            "grant", "revoke", "escape", "true", "false", "unknown", "interval",
            "current_date", "current_time", "current_timestamp", "separator", "partition",
            "over", "window", "rows", "range", "unbounded", "preceding", "following",
            "current", "row", "collate", "character", "charset", "engine", "auto_increment",
            "comment", "unsigned", "zerofill", "binary", "high_priority", "low_priority",
            "sql_calc_found_rows", "primary",
            // tipos
            "int", "integer", "smallint", "tinyint", "mediumint", "bigint", "decimal",
            "numeric", "float", "double", "real", "bit", "boolean", "bool", "date",
            "datetime", "timestamp", "time", "year", "char", "varchar", "text",
            "tinytext", "mediumtext", "longtext", "blob", "tinyblob", "mediumblob",
            "longblob", "enum", "json", "geometry"));

    private static final Set<String> FUNCTIONS = Set.copyOf(List.of(
            "count", "sum", "avg", "min", "max", "coalesce", "ifnull", "nullif", "cast",
            "convert", "round", "floor", "ceil", "ceiling", "abs", "mod", "power", "sqrt",
            "length", "char_length", "character_length", "substring", "substr", "left",
            "right", "concat", "concat_ws", "lower", "upper", "ucase", "lcase", "trim",
            "ltrim", "rtrim", "replace", "lpad", "rpad", "locate", "instr", "position",
            "format", "now", "curdate", "curtime", "sysdate", "date_format", "str_to_date",
            "datediff", "timestampdiff", "date_add", "date_sub", "adddate", "subdate",
            "year", "month", "day", "hour", "minute", "second", "dayofweek", "dayname",
            "monthname", "week", "weekday", "last_day", "group_concat", "row_number",
            "rank", "dense_rank", "ntile", "lead", "lag", "first_value", "last_value",
            "json_extract", "json_object", "json_array", "json_objectagg", "json_arrayagg",
            "json_contains", "json_search", "json_valid", "json_quote", "json_unquote",
            "greatest", "least", "rand", "uuid", "md5", "sha1", "sha2", "hex", "unhex",
            "if", "isnull"));

    private static boolean isReservedNonFunction(String w) {
        String low = w.toLowerCase(Locale.ROOT);
        return KEYWORDS.contains(low) && !FUNCTIONS.contains(low);
    }

    /**
     * Varre os tokens procurando chamadas JSON_OBJECT(...)/JSON_ARRAY(...) com
     * 2 ou mais virgulas no nivel 0 delas (ou seja, mais de um par chave/valor,
     * ou mais de 2 elementos) e marca o indice do "(" de abertura para quebra
     * em linhas. Chamadas simples (1 par/valor) ficam em linha unica.
     */
    private static Set<Integer> computeJsonBreakPositions(List<Tok> toks, boolean indentJson) {
        Set<Integer> result = new HashSet<>();
        if (!indentJson) {
            return result;
        }
        for (int i = 0; i < toks.size() - 1; i++) {
            Tok t = toks.get(i);
            if (t.type() != T.WORD || !JSON_AGG_FUNCS.contains(t.text().toLowerCase(Locale.ROOT))) {
                continue;
            }
            Tok next = toks.get(i + 1);
            if (next.type() != T.PUNCT || !next.text().equals("(")) {
                continue;
            }
            int parenIdx = i + 1;
            int d = 0;
            int commasAtTop = 0;
            for (int j = parenIdx; j < toks.size(); j++) {
                Tok tj = toks.get(j);
                if (tj.type() != T.PUNCT) {
                    continue;
                }
                if (tj.text().equals("(")) {
                    d++;
                } else if (tj.text().equals(")")) {
                    d--;
                    if (d == 0) {
                        break;
                    }
                } else if (tj.text().equals(",") && d == 1) {
                    commasAtTop++;
                }
            }
            if (commasAtTop >= 2) {
                result.add(parenIdx);
            }
        }
        return result;
    }

    // ================= Regra da maioria para caixa de alias =================

    private enum AliasKind { TABLE, COLUMN }

    private record AliasDef(int tokenIndex, String text, AliasKind kind) {
    }

    /** Contexto de clausula usado apenas para achar aliases (independente do Run/layout). */
    private static final int CLAUSE_OTHER = 0;
    private static final int CLAUSE_SELECT = 1;
    private static final int CLAUSE_FROM = 2;

    private static boolean isReservedWord(String lower) {
        return KEYWORDS.contains(lower);
    }

    /**
     * +1 se o texto e todo maiusculo (e tem letra), -1 se e todo minusculo,
     * 0 se nao tem letra ou e caixa mista (nao vota na maioria).
     */
    private static int aliasCaseVote(String text) {
        boolean hasLetter = false;
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetter(text.charAt(i))) {
                hasLetter = true;
                break;
            }
        }
        if (!hasLetter) {
            return 0;
        }
        String upper = text.toUpperCase(Locale.ROOT);
        String lower = text.toLowerCase(Locale.ROOT);
        if (text.equals(upper) && !text.equals(lower)) {
            return 1;
        }
        if (text.equals(lower) && !text.equals(upper)) {
            return -1;
        }
        return 0;
    }

    /**
     * Encontra toda definicao de alias de TABELA (em FROM/JOIN/UPDATE,
     * explicita via AS ou implicita — "tabela t"/"tabela AS t") e de COLUNA
     * (explicita via AS em SELECT/RETURNING), conta quantas foram escritas
     * toda maiuscula vs toda minuscula pelo PROPRIO usuario e, se houver uma
     * maioria clara, reescreve TODOS os alias (definicao + toda referencia
     * "alias.coluna" de alias de tabela) para essa caixa — protege contra o
     * MySQL tratar alias de tabela como case-sensitive de forma inconsistente
     * dentro da mesma instrucao (ex.: "FROM pedidos P ... WHERE p.status=..."
     * vira "FROM pedidos P ... WHERE P.status=..." se a maioria for maiuscula).
     * <p>
     * So identificadores ENTRE CRASES/ASPAS (T.QUOTED) nunca sao tocados —
     * quem usa crase esta pedindo preservacao exata do nome. Sem maioria
     * clara (empate ou nenhum alias encontrado), os tokens voltam inalterados.
     */
    private static List<Tok> normalizeAliasCase(List<Tok> toks) {
        List<AliasDef> defs = new ArrayList<>();
        int depth = 0;
        int clause = CLAUSE_OTHER;
        boolean expectTableName = false;

        for (int i = 0; i < toks.size(); i++) {
            Tok t = toks.get(i);
            if (t.type() == T.PUNCT) {
                switch (t.text()) {
                    case "(" -> depth++;
                    case ")" -> depth = Math.max(0, depth - 1);
                    case "," -> {
                        if (depth == 0 && clause == CLAUSE_FROM) {
                            expectTableName = true;
                        }
                    }
                    case ";" -> {
                        clause = CLAUSE_OTHER;
                        depth = 0;
                        expectTableName = false;
                    }
                    default -> {
                    }
                }
                continue;
            }
            if (t.type() != T.WORD || depth != 0) {
                continue;
            }
            String low = t.text().toLowerCase(Locale.ROOT);

            if (low.equals("select") || low.equals("returning")) {
                clause = CLAUSE_SELECT;
                expectTableName = false;
                continue;
            }
            if (low.equals("from") || low.equals("update")) {
                clause = CLAUSE_FROM;
                expectTableName = true;
                continue;
            }
            if (JOIN_WORDS.contains(low)) {
                clause = CLAUSE_FROM;
                expectTableName = true;
                continue;
            }
            if (low.equals("on") || low.equals("using")) {
                clause = CLAUSE_OTHER;
                expectTableName = false;
                continue;
            }
            if (low.equals("as")) {
                if (i + 1 < toks.size() && toks.get(i + 1).type() == T.WORD) {
                    Tok aliasTok = toks.get(i + 1);
                    if (!isReservedWord(aliasTok.text().toLowerCase(Locale.ROOT))) {
                        AliasKind kind = (clause == CLAUSE_FROM) ? AliasKind.TABLE : AliasKind.COLUMN;
                        defs.add(new AliasDef(i + 1, aliasTok.text(), kind));
                    }
                }
                expectTableName = false;
                continue;
            }
            if (CLAUSE_STARTERS.contains(low)) {
                clause = CLAUSE_OTHER;
                expectTableName = false;
                continue;
            }
            if (clause == CLAUSE_FROM && expectTableName) {
                expectTableName = false;
                // "schema.tabela": pula o "." e o proximo nome, o alias (se
                // houver) vem so depois dele.
                int j = i;
                while (j + 2 < toks.size() && toks.get(j + 1).type() == T.PUNCT
                        && toks.get(j + 1).text().equals(".")
                        && (toks.get(j + 2).type() == T.WORD || toks.get(j + 2).type() == T.QUOTED)) {
                    j += 2;
                }
                if (j + 1 < toks.size() && toks.get(j + 1).type() == T.PUNCT
                        && toks.get(j + 1).text().equals("(")) {
                    continue; // funcao de tabela — nao arriscamos achar alias aqui
                }
                if (j + 1 < toks.size()) {
                    Tok next = toks.get(j + 1);
                    if (next.type() == T.WORD && !isReservedWord(next.text().toLowerCase(Locale.ROOT))) {
                        defs.add(new AliasDef(j + 1, next.text(), AliasKind.TABLE));
                    }
                }
            }
        }

        if (defs.isEmpty()) {
            return toks;
        }
        int upperVotes = 0;
        int lowerVotes = 0;
        for (AliasDef d : defs) {
            int v = aliasCaseVote(d.text());
            if (v > 0) {
                upperVotes++;
            } else if (v < 0) {
                lowerVotes++;
            }
        }
        if (upperVotes == lowerVotes) {
            return toks; // empate (ou so alias de caixa mista) — nao mexe
        }
        boolean targetUpper = upperVotes > lowerVotes;

        Set<String> tableAliasNamesLower = new HashSet<>();
        for (AliasDef d : defs) {
            if (d.kind() == AliasKind.TABLE) {
                tableAliasNamesLower.add(d.text().toLowerCase(Locale.ROOT));
            }
        }

        List<Tok> out = new ArrayList<>(toks);
        for (AliasDef d : defs) {
            Tok orig = out.get(d.tokenIndex());
            out.set(d.tokenIndex(), new Tok(T.WORD, recase(orig.text(), targetUpper)));
        }
        // Propaga a mesma caixa para toda referencia qualificada "alias.coluna"
        // de um alias de TABELA (ex.: normaliza tanto "P.nome" quanto "p.nome"
        // para a mesma caixa escolhida, mesmo longe da clausula FROM/JOIN).
        for (int i = 0; i < out.size() - 1; i++) {
            Tok t = out.get(i);
            if (t.type() != T.WORD) {
                continue;
            }
            String low = t.text().toLowerCase(Locale.ROOT);
            if (!tableAliasNamesLower.contains(low)) {
                continue;
            }
            Tok next = out.get(i + 1);
            if (next.type() == T.PUNCT && next.text().equals(".")) {
                out.set(i, new Tok(T.WORD, recase(t.text(), targetUpper)));
            }
        }
        return out;
    }

    private static String recase(String text, boolean upper) {
        return upper ? text.toUpperCase(Locale.ROOT) : text.toLowerCase(Locale.ROOT);
    }

    // ================= Execucao da formatacao =================

    private enum Mode { NONE, SELECT, FROM, BYLIST, SET }

    /** Texto em linhas com nocao de coluna — monta blocos (CASE) que depois sao encaixados na saida. */
    private static final class Lines {
        private final StringBuilder sb = new StringBuilder();

        /** Acrescenta texto (pode ter varias linhas: as seguintes mantem o recuo relativo ao ponto de insercao). */
        void append(String text) {
            String[] parts = text.split("\n", -1);
            int col = column();
            sb.append(parts[0]);
            for (int i = 1; i < parts.length; i++) {
                sb.append('\n');
                if (!parts[i].isEmpty()) {
                    sb.append(" ".repeat(col)).append(parts[i]);
                }
            }
        }

        void newLine(int col) {
            int end = sb.length();
            while (end > 0 && sb.charAt(end - 1) == ' ') {
                end--;
            }
            sb.setLength(end);
            sb.append('\n').append(" ".repeat(Math.max(0, col)));
        }

        int column() {
            return sb.length() - sb.lastIndexOf("\n") - 1;
        }

        int lineCount() {
            int n = 1;
            for (int i = 0; i < sb.length(); i++) {
                if (sb.charAt(i) == '\n') {
                    n++;
                }
            }
            return n;
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }

    private static final class Run {

        private final KeywordCase keywordCase;
        private final Style style;
        private final Set<Integer> jsonBreakParens;
        private final int indent;
        private final boolean indentJson;
        private final StringBuilder sb = new StringBuilder();

        private int depth = 0;
        private Mode mode = Mode.NONE;
        private boolean conditionCtx = false;
        private boolean pendingListItem = false;
        private boolean pendingContentBreak = false;
        private boolean firstListItemOfClause = true;
        private int betweenPending = 0;
        private boolean atLineStart = true;
        private Tok prev = null;
        private int riverWidth = 6;     // largura do "rio" (RIVER: keywords alinhadas a direita)
        private int content = 7;        // RIVER: coluna onde o conteudo comeca (riverWidth + 1)
        private int currentLineIndent = 0; // indentacao (em espacos) da linha atual

        // Alinhamento das condicoes de um JOIN (ON/AND/OR) — ver #joinConditionLine.
        // Independente do estilo escolhido: sem isto, o AND/OR de uma condicao
        // de JOIN usava o MESMO tratamento do WHERE (alinhado a direita no rio,
        // no RIVER, ou recuo generico de 4 espacos no STANDARD/COMMA_FIRST),
        // que nao tem nenhuma relacao com a coluna onde "ON" realmente ficou
        // (varia com o tamanho do nome da tabela/alias) — o resultado ficava
        // com o AND "puxado" de volta pra esquerda, desalinhado do ON.
        private int joinOnColumn = -1;
        private boolean inJoinCondition = false;

        // pilha de chamadas JSON em quebra: profundidade onde abriram e indentacao base
        private final Deque<Integer> jsonDepths = new ArrayDeque<>();
        private final Deque<Integer> jsonBaseIndents = new ArrayDeque<>();
        private boolean pendingJsonItem = false;

        Run(KeywordCase keywordCase, Style style, Set<Integer> jsonBreakParens, int indent, boolean indentJson) {
            this.keywordCase = keywordCase;
            this.style = style;
            this.jsonBreakParens = jsonBreakParens;
            this.indent = indent;
            this.indentJson = indentJson;
        }

        /** Estilos em que cada item de lista (colunas, ORDER BY...) vai para sua propria linha. */
        private boolean breaksLists() {
            return style != Style.COMPACT && style != Style.CLAUSES;
        }

        /** Estilos com coluna fixa de conteudo (o "rio"): RIVER e ALIGNED. */
        private boolean usesContentColumn() {
            return style == Style.RIVER || style == Style.ALIGNED;
        }

        /** Tokens da execucao atual — para {@link #opensSubquery} olhar adiante. */
        private List<Tok> toks = List.of();

        private boolean opensSubquery(int parenIdx) {
            if (parenIdx >= toks.size()) {
                return false;
            }
            Tok n = nextSignificant(toks, parenIdx + 1);
            return n != null && n.type() == T.WORD
                    && (n.text().equalsIgnoreCase("select") || n.text().equalsIgnoreCase("with"));
        }

        String run(List<Tok> toks) {
            this.toks = toks;
            riverWidth = computeRiverWidth(toks);
            content = riverWidth + 1;
            int idx = 0;
            while (idx < toks.size()) {
                Tok t = toks.get(idx);
                Tok next = (idx + 1 < toks.size()) ? toks.get(idx + 1) : null;
                switch (t.type()) {
                    case LINE_COMMENT -> {
                        if (!atLineStart) {
                            sb.append(' ');
                        }
                        sb.append(t.text());
                        trimTrailing();
                        sb.append('\n');
                        atLineStart = true;
                        prev = null;
                        idx++;
                    }
                    case BLOCK_COMMENT, STRING, NUMBER, QUOTED -> {
                        place(t, t.text());
                        idx++;
                    }
                    case WORD -> {
                        int after = tryCaseBlock(toks, idx);
                        idx = (after > idx) ? after : handleWord(t, next, idx);
                    }
                    case PUNCT -> {
                        int after = trySubquery(toks, idx);
                        if (after > idx) {
                            idx = after;
                        } else {
                            handlePunct(t, idx);
                            idx++;
                        }
                    }
                    default -> {
                        place(t, t.text());
                        idx++;
                    }
                }
            }
            return finish();
        }

        // ---------- CASE ... END ----------

        /**
         * Se {@code toks[idx]} e um CASE longo (ou com CASE/subconsulta
         * dentro), formata ate o END correspondente como bloco no estilo
         * atual e devolve o indice logo apos o END; senao devolve {@code idx}
         * (o CASE segue em linha, como qualquer expressao).
         */
        private int tryCaseBlock(List<Tok> toks, int idx) {
            Tok t = toks.get(idx);
            if (style == Style.COMPACT || !t.text().equalsIgnoreCase("case")) {
                return idx;
            }
            int end = matchingEnd(toks, idx);
            if (end < 0) {
                return idx;
            }
            List<Tok> whole = toks.subList(idx, end + 1);
            if (hasLineComment(whole)) {
                return idx;
            }
            String compact = new Run(keywordCase, Style.COMPACT, Set.of(), indent, false).run(whole);
            boolean complex = containsNestedCase(whole) || containsSubquery(whole) || topLevelWhenCount(whole) > 1;
            if (!complex && compact.length() <= INLINE_CASE_MAX
                    && currentColumn() + 1 + compact.length() <= MAX_LINE) {
                return idx;
            }
            String block = renderCase(whole);
            if (block == null) {
                return idx;
            }
            emitBlock(t, block, new Tok(T.WORD, display(toks.get(end).text())));
            return end + 1;
        }

        /** Monta o bloco CASE (coluna 0 = onde o CASE comeca); {@code null} se a estrutura nao for reconhecida. */
        private String renderCase(List<Tok> whole) {
            List<Tok> operand = new ArrayList<>();
            List<List<Tok>> conds = new ArrayList<>();
            List<List<Tok>> results = new ArrayList<>();
            List<Tok> elseExpr = null;
            List<Tok> current = operand;
            int paren = 0;
            int nested = 0;
            for (Tok tok : whole.subList(1, whole.size() - 1)) {
                String low = tok.type() == T.WORD ? tok.text().toLowerCase(Locale.ROOT) : "";
                if (paren == 0 && nested == 0 && tok.type() == T.WORD
                        && (low.equals("when") || low.equals("then") || low.equals("else"))) {
                    current = new ArrayList<>();
                    switch (low) {
                        case "when" -> conds.add(current);
                        case "then" -> results.add(current);
                        default -> elseExpr = current;
                    }
                    continue;
                }
                if (tok.type() == T.PUNCT && tok.text().equals("(")) {
                    paren++;
                } else if (tok.type() == T.PUNCT && tok.text().equals(")")) {
                    paren--;
                } else if (low.equals("case")) {
                    nested++;
                } else if (low.equals("end")) {
                    nested--;
                }
                current.add(tok);
            }
            if (conds.isEmpty() || conds.size() != results.size() || (elseExpr != null && elseExpr.isEmpty())) {
                return null;
            }
            for (int i = 0; i < conds.size(); i++) {
                if (conds.get(i).isEmpty() || results.get(i).isEmpty()) {
                    return null;
                }
            }
            boolean hanging = usesContentColumn();
            Lines out = new Lines();
            out.append(display(whole.get(0).text()));
            if (!operand.isEmpty()) {
                out.append(" ");
                out.append(fragment(operand));
            }
            int whenCol;
            if (hanging && out.lineCount() == 1) {
                out.append(" ");
                whenCol = out.column();
            } else {
                whenCol = hanging ? 5 : indent;
                out.newLine(whenCol);
            }
            String when = display("WHEN");
            String then = display("THEN");
            for (int i = 0; i < conds.size(); i++) {
                if (i > 0) {
                    out.newLine(whenCol);
                }
                out.append(when + " ");
                String cond = fragment(conds.get(i));
                out.append(cond);
                String result = fragment(results.get(i));
                boolean thenBelow = cond.contains("\n")
                        || out.column() + then.length() + 2 + firstLine(result).length() > MAX_LINE;
                if (thenBelow) {
                    out.newLine(whenCol);
                    out.append(then + " ");
                } else {
                    out.append(" " + then + " ");
                }
                out.append(result);
            }
            if (elseExpr != null) {
                out.newLine(whenCol);
                out.append(display("ELSE") + " ");
                out.append(fragment(elseExpr));
            }
            out.newLine(0);
            out.append(display(whole.get(whole.size() - 1).text()));
            return out.toString();
        }

        /** Formata um pedaco de expressao (condicao/resultado) no mesmo estilo — CASEs e subconsultas dentro dele viram bloco tambem. */
        private String fragment(List<Tok> toks) {
            return new Run(keywordCase, style, computeJsonBreakPositions(toks, indentJson), indent, indentJson)
                    .run(toks).strip();
        }

        private static String firstLine(String s) {
            int nl = s.indexOf('\n');
            return nl < 0 ? s : s.substring(0, nl);
        }

        /**
         * Escreve um bloco de varias linhas a partir da posicao atual: a 1a
         * linha continua onde o cursor esta; as demais mantem o recuo relativo
         * a coluna onde o bloco comecou.
         */
        private void emitBlock(Tok open, String block, Tok last) {
            String[] lines = block.split("\n", -1);
            place(open, lines[0]);
            int startCol = currentColumn() - lines[0].length();
            for (int i = 1; i < lines.length; i++) {
                trimTrailing();
                sb.append('\n');
                if (!lines[i].isEmpty()) {
                    sb.append(" ".repeat(Math.max(0, startCol))).append(lines[i]);
                }
            }
            atLineStart = false;
            prev = last;
        }

        private static int matchingEnd(List<Tok> toks, int caseIdx) {
            int d = 0;
            for (int i = caseIdx; i < toks.size(); i++) {
                Tok t = toks.get(i);
                if (t.type() == T.PUNCT && t.text().equals(";")) {
                    return -1;
                }
                if (t.type() != T.WORD) {
                    continue;
                }
                if (t.text().equalsIgnoreCase("case")) {
                    d++;
                } else if (t.text().equalsIgnoreCase("end")) {
                    d--;
                    if (d == 0) {
                        return i;
                    }
                }
            }
            return -1;
        }

        /** Quantos WHEN o CASE tem no proprio nivel (sem contar os de CASEs aninhados). */
        private static int topLevelWhenCount(List<Tok> caseToks) {
            int n = 0;
            int nested = 0;
            for (int i = 1; i < caseToks.size() - 1; i++) {
                Tok t = caseToks.get(i);
                if (t.type() != T.WORD) {
                    continue;
                }
                String low = t.text().toLowerCase(Locale.ROOT);
                if (low.equals("case")) {
                    nested++;
                } else if (low.equals("end")) {
                    nested--;
                } else if (low.equals("when") && nested == 0) {
                    n++;
                }
            }
            return n;
        }

        private static boolean containsNestedCase(List<Tok> caseToks) {
            for (int i = 1; i < caseToks.size(); i++) {
                if (caseToks.get(i).type() == T.WORD && caseToks.get(i).text().equalsIgnoreCase("case")) {
                    return true;
                }
            }
            return false;
        }

        // ---------- Subconsultas ----------

        /**
         * Se {@code toks[idx]} abre uma subconsulta ({@code (SELECT ...)} /
         * {@code (WITH ...)}), formata o conteudo com uma execucao propria do
         * MESMO estilo, encaixa o resultado no lugar e devolve o indice logo
         * apos o ")" que fecha; senao devolve {@code idx} (nada feito).
         */
        private int trySubquery(List<Tok> toks, int idx) {
            if (style == Style.COMPACT || !toks.get(idx).text().equals("(")) {
                return idx;
            }
            Tok first = nextSignificant(toks, idx + 1);
            if (first == null || first.type() != T.WORD) {
                return idx;
            }
            String low = first.text().toLowerCase(Locale.ROOT);
            if (!low.equals("select") && !low.equals("with")) {
                return idx;
            }
            int close = matchingParen(toks, idx);
            if (close < 0) {
                return idx;
            }
            List<Tok> inner = toks.subList(idx + 1, close);
            if (!hasLineComment(inner)) {
                String compact = new Run(keywordCase, Style.COMPACT, Set.of(), indent, false).run(inner);
                if (compact.length() <= INLINE_SUBQUERY_MAX && !containsSubquery(inner)) {
                    return idx; // curta: fica em linha, como antes
                }
            }
            String body = new Run(keywordCase, style, computeJsonBreakPositions(inner, indentJson), indent, indentJson)
                    .run(inner);
            emitSubquery(toks.get(idx), body);
            return close + 1;
        }

        private void emitSubquery(Tok open, String body) {
            place(open, "(");
            String[] lines = body.split("\n", -1);
            int lineIndent = leadingSpaces();
            if (usesContentColumn()) {
                // RIVER/ALIGNED: comeca logo apos o "(" e as demais linhas
                // alinham pela mesma coluna (mantendo o "rio" da subconsulta).
                int pad0 = countLeadingSpaces(lines[0]);
                int shift = Math.max(0, currentColumn() - pad0);
                sb.append(lines[0].substring(pad0));
                for (int i = 1; i < lines.length; i++) {
                    sb.append('\n');
                    if (!lines[i].isEmpty()) {
                        sb.append(" ".repeat(shift)).append(lines[i]);
                    }
                }
                sb.append(')');
            } else {
                // Demais estilos: bloco indentado entre "(" e ")".
                int inner = lineIndent + indent;
                for (String line : lines) {
                    sb.append('\n');
                    if (!line.isEmpty()) {
                        sb.append(" ".repeat(inner)).append(line);
                    }
                }
                sb.append('\n').append(" ".repeat(lineIndent)).append(')');
                currentLineIndent = lineIndent;
            }
            atLineStart = false;
            prev = new Tok(T.PUNCT, ")");
        }

        /** Espacos no comeco da linha atual (onde o "(" foi escrito). */
        private int leadingSpaces() {
            int start = sb.lastIndexOf("\n") + 1;
            int n = 0;
            while (start + n < sb.length() && sb.charAt(start + n) == ' ') {
                n++;
            }
            return n;
        }

        private static int countLeadingSpaces(String s) {
            int n = 0;
            while (n < s.length() && s.charAt(n) == ' ') {
                n++;
            }
            return n;
        }

        private static Tok nextSignificant(List<Tok> toks, int from) {
            for (int i = from; i < toks.size(); i++) {
                T type = toks.get(i).type();
                if (type != T.LINE_COMMENT && type != T.BLOCK_COMMENT) {
                    return toks.get(i);
                }
            }
            return null;
        }

        private static int matchingParen(List<Tok> toks, int open) {
            int d = 0;
            for (int i = open; i < toks.size(); i++) {
                Tok t = toks.get(i);
                if (t.type() != T.PUNCT) {
                    continue;
                }
                if (t.text().equals("(")) {
                    d++;
                } else if (t.text().equals(")")) {
                    d--;
                    if (d == 0) {
                        return i;
                    }
                } else if (t.text().equals(";")) {
                    return -1; // parenteses sem fechar nesta instrucao
                }
            }
            return -1;
        }

        private static boolean containsSubquery(List<Tok> toks) {
            for (int i = 0; i < toks.size(); i++) {
                if (toks.get(i).type() == T.PUNCT && toks.get(i).text().equals("(")) {
                    Tok n = nextSignificant(toks, i + 1);
                    if (n != null && n.type() == T.WORD && (n.text().equalsIgnoreCase("select")
                            || n.text().equalsIgnoreCase("with"))) {
                        return true;
                    }
                }
            }
            return false;
        }

        private static boolean hasLineComment(List<Tok> toks) {
            for (Tok t : toks) {
                if (t.type() == T.LINE_COMMENT) {
                    return true;
                }
            }
            return false;
        }

        /** Largura do rio (RIVER) = maior keyword de clausula presente. */
        private int computeRiverWidth(List<Tok> toks) {
            int width = 6;
            int d = 0;
            for (int i = 0; i < toks.size(); i++) {
                Tok t = toks.get(i);
                if (t.type() == T.PUNCT) {
                    if (t.text().equals("(")) {
                        d++;
                    } else if (t.text().equals(")")) {
                        d--;
                    }
                    continue;
                }
                if (t.type() == T.WORD && d == 0) {
                    String l = t.text().toLowerCase(Locale.ROOT);
                    if ((l.equals("group") || l.equals("order")) && i + 1 < toks.size()
                            && toks.get(i + 1).text().equalsIgnoreCase("by")) {
                        width = Math.max(width, 8);
                    } else if (l.equals("returning")) {
                        width = Math.max(width, 9);
                    }
                }
            }
            return width;
        }

        private int handleWord(Tok t, Tok next, int idx) {
            String low = t.text().toLowerCase(Locale.ROOT);
            if (depth == 0) {
                // "(" logo depois = chamada de funcao (LEFT(...), RIGHT(...)),
                // EXCETO quando abre uma subconsulta: "JOIN (SELECT ...)".
                boolean nextParen = next != null && next.type() == T.PUNCT
                        && next.text().equals("(") && !opensSubquery(idx + 1);

                // GROUP BY / ORDER BY como uma unica frase (consome o BY)
                if ((low.equals("group") || low.equals("order"))
                        && next != null && next.text().equalsIgnoreCase("by")) {
                    startClause(display(t.text()) + " BY", true);
                    mode = Mode.BYLIST;
                    conditionCtx = false;
                    betweenPending = 0;
                    pendingListItem = false;
                    return idx + 2;
                }
                if (CLAUSE_STARTERS.contains(low)) {
                    startClause(display(t.text()), LIST_CLAUSES.contains(low));
                    // CLAUSES deixa a lista na linha da clausula — mas, se algum
                    // item vira bloco (CASE longo, subconsulta), cada item vai
                    // para a sua linha, senao os blocos ficariam empilhados de lado.
                    clauseItemsBreak = style == Style.CLAUSES && LIST_CLAUSES.contains(low)
                            && clauseHasBlock(idx + 1);
                    conditionCtx = false;
                    inJoinCondition = false;
                    betweenPending = 0;
                    pendingListItem = false;
                    applyClauseMode(low);
                    return idx + 1;
                }
                // JOIN (a menos que seja a funcao LEFT(/RIGHT( etc.)
                if (JOIN_WORDS.contains(low) && !nextParen) {
                    boolean prevJoin = prev != null && prev.type() == T.WORD
                            && JOIN_WORDS.contains(prev.text().toLowerCase(Locale.ROOT));
                    if (!prevJoin) {
                        startJoin();
                        conditionCtx = false;
                        inJoinCondition = false;
                        joinOnColumn = -1;
                        mode = Mode.NONE;
                        betweenPending = 0;
                        pendingListItem = false;
                    }
                    placeWord(t);
                    // O nome da tabela do JOIN fica na mesma linha da keyword
                    // (ex.: "INNER JOIN pedidos p ON ..."), sem quebra — igual
                    // ao FROM. Antes, o STANDARD forcava uma quebra aqui,
                    // jogando o nome da tabela pra uma 3a linha sem necessidade.
                    return idx + 1;
                }
                if (low.equals("on")) {
                    placeWord(t);
                    conditionCtx = true;
                    inJoinCondition = true;
                    joinOnColumn = currentColumn() - 2; // coluna onde o "ON" comecou
                    mode = Mode.NONE;
                    return idx + 1;
                }
                if ((low.equals("and") || low.equals("or"))
                        && conditionCtx && betweenPending == 0) {
                    if (inJoinCondition) {
                        joinConditionLine(display(t.text()));
                    } else {
                        conditionLine(display(t.text()));
                    }
                    return idx + 1;
                }
                if (low.equals("and") && betweenPending > 0) {
                    betweenPending--;
                    placeWord(t);
                    return idx + 1;
                }
                if (low.equals("between")) {
                    betweenPending++;
                    placeWord(t);
                    return idx + 1;
                }
            }
            placeWord(t);
            return idx + 1;
        }

        private void handlePunct(Tok t, int idx) {
            String p = t.text();
            switch (p) {
                case "(" -> {
                    boolean jsonBreakHere = jsonBreakParens.contains(idx);
                    place(t, "(");
                    depth++;
                    if (jsonBreakHere) {
                        jsonDepths.push(depth);
                        jsonBaseIndents.push(currentLineIndent);
                        pendingJsonItem = true;
                    }
                }
                case ")" -> {
                    boolean closingJson = !jsonDepths.isEmpty() && jsonDepths.peek() == depth;
                    int baseIndent = closingJson ? jsonBaseIndents.peek() : 0;
                    if (closingJson) {
                        jsonDepths.pop();
                        jsonBaseIndents.pop();
                        breakToIndent(baseIndent);
                        pendingJsonItem = false;
                    }
                    depth = Math.max(0, depth - 1);
                    place(t, ")");
                }
                case "," -> {
                    boolean jsonListHere = !jsonDepths.isEmpty() && jsonDepths.peek() == depth;
                    if (jsonListHere) {
                        place(t, ",");
                        pendingJsonItem = true;
                    } else if (depth == 0 && style == Style.COMMA_FIRST && isListMode()) {
                        // virgula nao e impressa aqui: vai no inicio da proxima linha
                        pendingListItem = true;
                    } else {
                        place(t, ",");
                        if (depth == 0 && isListMode() && (breaksLists() || clauseItemsBreak)) {
                            pendingListItem = true;
                        }
                    }
                }
                case ";" -> {
                    place(t, ";");
                    trimTrailing();
                    // COMPACT: uma instrucao por linha, sem linha em branco entre elas
                    sb.append(style == Style.COMPACT ? "\n" : "\n\n");
                    atLineStart = true;
                    prev = null;
                    depth = 0;
                    mode = Mode.NONE;
                    conditionCtx = false;
                    inJoinCondition = false;
                    joinOnColumn = -1;
                    betweenPending = 0;
                    pendingListItem = false;
                    pendingContentBreak = false;
                    currentLineIndent = 0;
                    jsonDepths.clear();
                    jsonBaseIndents.clear();
                    pendingJsonItem = false;
                }
                default -> place(t, p);
            }
        }

        private boolean isListMode() {
            return mode == Mode.SELECT || mode == Mode.BYLIST || mode == Mode.SET;
        }

        private void applyClauseMode(String low) {
            switch (low) {
                case "select" -> mode = Mode.SELECT;
                case "from" -> mode = Mode.FROM;
                case "set" -> mode = Mode.SET;
                case "where", "having" -> {
                    mode = Mode.NONE;
                    conditionCtx = true;
                }
                default -> mode = Mode.NONE;
            }
        }

        private void placeWord(Tok t) {
            place(t, display(t.text()));
        }

        private void place(Tok tok, String text) {
            if (pendingJsonItem && tok.type() != T.PUNCT) {
                int base = jsonBaseIndents.isEmpty() ? currentLineIndent : jsonBaseIndents.peek();
                breakToIndent(base + indent);
                pendingJsonItem = false;
            } else if (pendingListItem && depth == 0) {
                if (!isSelectModifier(tok)) {
                    itemLine();
                    pendingListItem = false;
                }
            } else if (pendingContentBreak && depth == 0 && !isSelectModifier(tok)) {
                // DISTINCT/ALL ficam na linha do SELECT; a quebra espera o 1o item
                pendingContentBreak = false;
                boolean commaFirstList = style == Style.COMMA_FIRST && isListMode();
                breakToIndent(commaFirstList ? indent + 2 : indent);
                if (commaFirstList) {
                    firstListItemOfClause = false;
                }
            }
            String sep = atLineStart ? "" : separator(prev, tok);
            sb.append(sep).append(text);
            unaryTok = (tok.type() == T.PUNCT && (text.equals("-") || text.equals("+")) && isUnaryContext(prev))
                    ? tok : null;
            atLineStart = false;
            prev = tok;
        }

        /** CLAUSES: a lista desta clausula tem bloco, entao cada item vai para a sua linha — ver {@link #handleWord}. */
        private boolean clauseItemsBreak;
        /** CLAUSES: coluna logo apos a palavra da clausula ("SELECT " = 7) — onde os itens quebrados alinham. */
        private int clauseContentColumn = 7;

        /**
         * A clausula que comeca em {@code from} (ate a proxima clausula de
         * nivel 0 ou ";") tem algum CASE/subconsulta que vai virar bloco?
         */
        private boolean clauseHasBlock(int from) {
            int d = 0;
            for (int i = from; i < toks.size(); i++) {
                Tok t = toks.get(i);
                String low = t.text().toLowerCase(Locale.ROOT);
                if (t.type() == T.PUNCT) {
                    if (low.equals(";")) {
                        return false;
                    }
                    if (low.equals("(")) {
                        if (d >= 0 && opensSubquery(i)) {
                            int close = matchingParen(toks, i);
                            if (close > i) {
                                String c = new Run(keywordCase, Style.COMPACT, Set.of(), indent, false)
                                        .run(toks.subList(i + 1, close));
                                if (c.length() > INLINE_SUBQUERY_MAX) {
                                    return true;
                                }
                            }
                        }
                        d++;
                    } else if (low.equals(")")) {
                        d--;
                    }
                    continue;
                }
                if (t.type() != T.WORD) {
                    continue;
                }
                if (d == 0 && (CLAUSE_STARTERS.contains(low) || low.equals("group") || low.equals("order"))) {
                    return false;
                }
                if (low.equals("case")) {
                    int end = matchingEnd(toks, i);
                    if (end > i) {
                        List<Tok> whole = toks.subList(i, end + 1);
                        String c = new Run(keywordCase, Style.COMPACT, Set.of(), indent, false).run(whole);
                        if (containsNestedCase(whole) || containsSubquery(whole) || topLevelWhenCount(whole) > 1
                                || c.length() > INLINE_CASE_MAX) {
                            return true;
                        }
                        i = end;
                    }
                }
            }
            return false;
        }

        /** Sinal +/- que e UNARIO (ex.: "THEN -valor") — o proximo token vem colado nele. */
        private Tok unaryTok;

        /** {@code true} se um +/- logo depois de {@code p} e sinal (nao subtracao). */
        private static boolean isUnaryContext(Tok p) {
            if (p == null) {
                return true;
            }
            String x = p.text().toLowerCase(Locale.ROOT);
            if (p.type() == T.PUNCT) {
                return !x.equals(")");
            }
            return p.type() == T.WORD && UNARY_AFTER_WORDS.contains(x);
        }

        private static boolean isSelectModifier(Tok tok) {
            return tok.type() == T.WORD && SELECT_MODIFIERS.contains(tok.text().toLowerCase(Locale.ROOT));
        }

        /** Inicia uma clausula (SELECT/FROM/WHERE/...), estilo-dependente. */
        private void startClause(String phrase, boolean listBearing) {
            switch (style) {
                case COMPACT -> inlinePhrase(phrase);
                case CLAUSES -> {
                    plainLine(phrase, 0);
                    currentLineIndent = 0;
                    clauseContentColumn = phrase.length() + 1;
                }
                case ALIGNED -> {
                    if (SET_OPERATORS.contains(phrase.toLowerCase(Locale.ROOT))) {
                        plainLine(phrase, 0);
                    } else {
                        alignedLine(phrase);
                    }
                    currentLineIndent = content;
                }
                case RIVER -> {
                    riverLine(phrase);
                    currentLineIndent = content;
                }
                case STANDARD -> {
                    plainLine(phrase, 0);
                    // Antes, TODA clausula (inclusive FROM/WHERE/LIMIT, que tem
                    // um unico valor) quebrava a clausula sozinha numa linha e
                    // jogava o conteudo pra linha seguinte — "FROM\n    tabela"
                    // em vez de "FROM tabela". Igual ao COMMA_FIRST: so listas
                    // de verdade (SELECT, GROUP/ORDER BY, SET, VALUES,
                    // RETURNING) quebram; o resto mantem o 1o valor na mesma
                    // linha da clausula, que e o padrao usado pela maioria das
                    // IDEs de banco (DataGrip, DBeaver, pgAdmin).
                    if (listBearing) {
                        pendingContentBreak = true;
                    } else {
                        currentLineIndent = 0;
                    }
                }
                case COMMA_FIRST -> {
                    if (listBearing) {
                        plainLine(phrase, 0);
                        pendingContentBreak = true;
                    } else {
                        plainLine(phrase, 0);
                        currentLineIndent = 0;
                    }
                }
                default -> riverLine(phrase);
            }
            firstListItemOfClause = true;
        }

        /**
         * Inicia um JOIN, estilo-dependente. No STANDARD, a keyword (ex.: "INNER
         * JOIN") fica nesta linha; a quebra para o conteudo (nome da tabela) so
         * e agendada depois, quando a ULTIMA palavra do JOIN for colocada (ver
         * {@link #handleWord}), para nao quebrar entre "INNER" e "JOIN".
         */
        private void startJoin() {
            switch (style) {
                case COMPACT -> {
                    // fica na mesma linha
                }
                case RIVER, ALIGNED -> {
                    joinLine();
                    currentLineIndent = content;
                }
                case CLAUSES, STANDARD, COMMA_FIRST -> {
                    plainLine(null, 0);
                    currentLineIndent = 0;
                }
                default -> joinLine();
            }
        }

        /** Continuacao de condicao (AND/OR) do WHERE/HAVING, estilo-dependente. */
        private void conditionLine(String phrase) {
            switch (style) {
                case COMPACT, CLAUSES -> inlinePhrase(phrase);
                case ALIGNED -> {
                    alignedLine(phrase);
                    currentLineIndent = content;
                }
                case RIVER -> {
                    riverLine(phrase);
                    currentLineIndent = content;
                }
                default -> {
                    breakToIndent(indent);
                    sb.append(phrase);
                    atLineStart = false;
                    prev = new Tok(T.WORD, lastWord(phrase));
                }
            }
        }

        /**
         * Continuacao de condicao (AND/OR) de uma condicao ON de JOIN — IGUAL
         * em qualquer estilo (RIVER/STANDARD/COMMA_FIRST), diferente de
         * {@link #conditionLine}: "ON"/"AND"/"OR" formam seu proprio "rio"
         * local, alinhados a direita entre si (ver {@link #joinOnColumn}, a
         * coluna onde "ON" comecou), de forma que o CONTEUDO de cada condicao
         * (o texto logo apos a palavra-chave) sempre comeca na MESMA coluna,
         * por exemplo:
         * <pre>
         *      INNER JOIN pedidos p
         *              ON p.cliente_id = c.id
         *             AND p.status = 'ATIVO'
         * </pre>
         */
        private void joinConditionLine(String phrase) {
            if (style == Style.COMPACT || style == Style.CLAUSES) {
                inlinePhrase(phrase);
                return;
            }
            int startColumn = Math.max(0, joinOnColumn + 2 - phrase.length());
            breakToIndent(startColumn);
            sb.append(phrase);
            atLineStart = false;
            prev = new Tok(T.WORD, lastWord(phrase));
        }

        /** Coluna (0-based) onde o cursor de escrita esta na linha atual. */
        private int currentColumn() {
            int nl = sb.lastIndexOf("\n");
            return sb.length() - nl - 1;
        }

        /** Nova linha em branco (sem texto), so para preparar uma quebra antes do proximo token. */
        private void plainLine(String phrase, int indent) {
            if (sb.length() > 0 && !atLineStart) {
                trimTrailing();
                sb.append('\n');
            }
            if (indent > 0) {
                sb.append(" ".repeat(indent));
            }
            if (phrase != null) {
                sb.append(phrase);
                atLineStart = false;
                prev = new Tok(T.WORD, lastWord(phrase));
            } else {
                atLineStart = true;
                prev = null;
            }
            currentLineIndent = indent;
        }

        /** Linha de clausula no "rio" (RIVER): keyword alinhada a direita + espaco. */
        private void riverLine(String phrase) {
            if (sb.length() > 0 && !atLineStart) {
                trimTrailing();
                sb.append('\n');
            }
            int pad = Math.max(0, riverWidth - phrase.length());
            sb.append(" ".repeat(pad)).append(phrase);
            atLineStart = false;
            prev = new Tok(T.WORD, lastWord(phrase));
        }

        /**
         * Linha de clausula no ALIGNED (tabulado): keyword na margem esquerda,
         * completada com espacos ate a coluna de conteudo — o que vem depois
         * comeca sempre na mesma coluna, como numa tabela.
         */
        private void alignedLine(String phrase) {
            if (sb.length() > 0 && !atLineStart) {
                trimTrailing();
                sb.append('\n');
            }
            int pad = Math.max(1, content - phrase.length());
            sb.append(phrase).append(" ".repeat(pad));
            atLineStart = true; // o proximo token entra sem separador extra
            prev = null;
        }

        /** Palavra-chave na mesma linha (COMPACT/CLAUSES), separada por um espaco. */
        private void inlinePhrase(String phrase) {
            if (!atLineStart) {
                trimTrailing();
                sb.append(' ');
            }
            sb.append(phrase);
            atLineStart = false;
            prev = new Tok(T.WORD, lastWord(phrase));
        }

        /** Nova linha na coluna de conteudo do RIVER/ALIGNED (usada por JOINs). */
        private void joinLine() {
            if (sb.length() > 0 && !atLineStart) {
                trimTrailing();
                sb.append('\n');
            }
            sb.append(" ".repeat(content));
            atLineStart = true;
            prev = null;
        }

        /** Nova linha generica indentada em {@code spaces} espacos. */
        private void breakToIndent(int spaces) {
            trimTrailing();
            sb.append('\n').append(" ".repeat(Math.max(0, spaces)));
            atLineStart = true;
            prev = null;
            currentLineIndent = Math.max(0, spaces);
        }

        /** Nova linha de item de lista (colunas, itens de GROUP/ORDER BY, SET...). */
        private void itemLine() {
            if (style == Style.COMMA_FIRST) {
                trimTrailing();
                int valueColumn = indent + 2;
                if (firstListItemOfClause) {
                    sb.append('\n').append(" ".repeat(valueColumn));
                } else {
                    sb.append('\n').append(" ".repeat(indent)).append(", ");
                }
                atLineStart = false; // o cursor ja esta posicionado no inicio do valor
                prev = null;
                currentLineIndent = valueColumn;
                firstListItemOfClause = false;
                return;
            }
            int col = usesContentColumn() ? content : (style == Style.CLAUSES ? clauseContentColumn : indent);
            breakToIndent(col);
            firstListItemOfClause = false;
        }

        private void trimTrailing() {
            int end = sb.length();
            while (end > 0 && (sb.charAt(end - 1) == ' ' || sb.charAt(end - 1) == '\t')) {
                end--;
            }
            sb.setLength(end);
        }

        private String display(String text) {
            if (keywordCase == KeywordCase.PRESERVE) {
                return text;
            }
            String low = text.toLowerCase(Locale.ROOT);
            if (KEYWORDS.contains(low) || FUNCTIONS.contains(low)) {
                return keywordCase == KeywordCase.UPPER
                        ? text.toUpperCase(Locale.ROOT)
                        : low;
            }
            return text;
        }

        private static String lastWord(String phrase) {
            int sp = phrase.lastIndexOf(' ');
            return phrase.substring(sp + 1);
        }

        private String separator(Tok p, Tok cur) {
            if (p == null) {
                return "";
            }
            if (p == unaryTok) {
                return ""; // "-" unario colado: "-quantidade"
            }
            String c = cur.text();
            if (c.equals(",") || c.equals(";") || c.equals(")") || c.equals(".")) {
                return "";
            }
            if (TIGHT_OPERATORS.contains(c) || TIGHT_OPERATORS.contains(p.text())) {
                return "";
            }
            if (p.text().equals("(") || p.text().equals(".")) {
                return "";
            }
            if (c.equals("(")) {
                if (p.type() == T.WORD) {
                    return isReservedNonFunction(p.text()) ? " " : "";
                }
                if (p.type() == T.QUOTED) {
                    return "";
                }
                return " ";
            }
            return " ";
        }

        private String finish() {
            // remove espacos/linhas em branco no final
            int end = sb.length();
            while (end > 0 && Character.isWhitespace(sb.charAt(end - 1))) {
                end--;
            }
            sb.setLength(end);
            return sb.toString();
        }
    }
}
