package com.nureal.ide.editor.formatacao;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import com.nureal.ide.compartilhado.log.AppLogger;

/**
 * Persiste as preferencias de formatacao de SQL e a fonte do editor em
 *   ~/.nureal-ide/format.conf
 *
 * Guarda: preset de formatacao (ver {@link SqlFormatter.Style}), caixa das
 * palavras-chave (MAIUSCULAS / minusculas / como digitado), largura do recuo
 * (2 ou 4 espacos), se chamadas JSON_OBJECT/JSON_ARRAY com varios pares sao
 * indentadas em linhas, e a familia de fonte do editor (vazio = escolha
 * automatica do sistema).
 * <p>
 * Arquivos antigos com {@code upperKeywords=true|false} continuam sendo
 * lidos (viram UPPER/PRESERVE).
 */
public class FormatPreferences {

    private static final String DIR_NAME = ".nureal-ide";
    private static final String FILE_NAME = "format.conf";

    // Era RIVER (estilo Oracle/PL-SQL Developer). Trocado para STANDARD, que
    // e o preset mais proximo do que a maioria das IDEs de banco usa por
    // padrao (DataGrip, DBeaver, pgAdmin) — pedido do usuario.
    public static final SqlFormatter.Style DEFAULT_STYLE = SqlFormatter.Style.STANDARD;

    private final Path file;

    public FormatPreferences() {
        this(Paths.get(System.getProperty("user.home"), DIR_NAME, FILE_NAME));
    }

    public FormatPreferences(Path file) {
        this.file = file;
    }

    /** Estado imutavel das preferencias de formatacao. */
    public record State(SqlFormatter.Style style, SqlFormatter.KeywordCase keywordCase, int indentWidth,
                         boolean indentJson, String editorFontFamily) {

        public State {
            style = (style == null) ? DEFAULT_STYLE : style;
            keywordCase = (keywordCase == null) ? SqlFormatter.KeywordCase.UPPER : keywordCase;
            indentWidth = (indentWidth == 2) ? 2 : SqlFormatter.DEFAULT_INDENT;
            editorFontFamily = (editorFontFamily == null) ? "" : editorFontFamily;
        }

        public static State defaults() {
            return new State(DEFAULT_STYLE, SqlFormatter.KeywordCase.UPPER, SqlFormatter.DEFAULT_INDENT, true, "");
        }

        public State withStyle(SqlFormatter.Style s) {
            return new State(s, keywordCase, indentWidth, indentJson, editorFontFamily);
        }

        public State withKeywordCase(SqlFormatter.KeywordCase kc) {
            return new State(style, kc, indentWidth, indentJson, editorFontFamily);
        }

        public State withIndentWidth(int width) {
            return new State(style, keywordCase, width, indentJson, editorFontFamily);
        }

        public State withIndentJson(boolean value) {
            return new State(style, keywordCase, indentWidth, value, editorFontFamily);
        }

        public State withEditorFontFamily(String family) {
            return new State(style, keywordCase, indentWidth, indentJson, family);
        }

        /** Constroi o SqlFormatter correspondente a este estado. */
        public SqlFormatter buildFormatter() {
            return new SqlFormatter(keywordCase, style, indentJson, indentWidth);
        }
    }

    public State load() throws IOException {
        if (!Files.exists(file)) {
            return State.defaults();
        }
        SqlFormatter.Style style = DEFAULT_STYLE;
        SqlFormatter.KeywordCase keywordCase = null;
        Boolean legacyUpper = null;
        int indentWidth = SqlFormatter.DEFAULT_INDENT;
        boolean indentJson = true;
        String fontFamily = "";

        for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            String value = line.substring(eq + 1).trim();
            switch (key) {
                case "style" -> style = parseStyle(value);
                case "keywordCase" -> keywordCase = parseKeywordCase(value);
                case "upperKeywords" -> legacyUpper = Boolean.parseBoolean(value);
                case "indentWidth" -> indentWidth = parseIndent(value);
                case "indentJson" -> indentJson = Boolean.parseBoolean(value);
                case "editorFontFamily" -> fontFamily = value;
                default -> {
                    // ignora chaves desconhecidas (versoes futuras)
                }
            }
        }
        if (keywordCase == null) {
            keywordCase = (legacyUpper == null || legacyUpper)
                    ? SqlFormatter.KeywordCase.UPPER : SqlFormatter.KeywordCase.PRESERVE;
        }
        return new State(style, keywordCase, indentWidth, indentJson, fontFamily);
    }

    public void save(State state) throws IOException {
        Path parent = file.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        StringBuilder sb = new StringBuilder();
        sb.append("# Nureal Database IDE - formatacao de SQL e fonte do editor\n\n");
        sb.append("style=").append(state.style().name()).append('\n');
        sb.append("keywordCase=").append(state.keywordCase().name()).append('\n');
        sb.append("indentWidth=").append(state.indentWidth()).append('\n');
        sb.append("indentJson=").append(state.indentJson()).append('\n');
        sb.append("editorFontFamily=").append(state.editorFontFamily()).append('\n');
        Files.write(file, sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static SqlFormatter.KeywordCase parseKeywordCase(String s) {
        try {
            return SqlFormatter.KeywordCase.valueOf(s.trim());
        } catch (Exception ex) {
            AppLogger.fine("Caixa de palavras-chave invalida no arquivo de preferencias: " + s, ex);
            return SqlFormatter.KeywordCase.UPPER;
        }
    }

    private static int parseIndent(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException ex) {
            return SqlFormatter.DEFAULT_INDENT;
        }
    }

    private static SqlFormatter.Style parseStyle(String s) {
        try {
            return SqlFormatter.Style.valueOf(s.trim());
        } catch (Exception ex) {
            AppLogger.fine("Valor de estilo de formatacao invalido no arquivo de preferencias: " + s, ex);
            return DEFAULT_STYLE;
        }
    }
}
