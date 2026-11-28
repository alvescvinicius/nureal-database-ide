package com.nureal.ide.editor.formatacao;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FormatPreferencesTest {

    @TempDir
    Path dir;

    @Test
    void salvaERecarregaTodasAsOpcoes() throws Exception {
        FormatPreferences prefs = new FormatPreferences(dir.resolve("format.conf"));
        FormatPreferences.State state = FormatPreferences.State.defaults()
                .withStyle(SqlFormatter.Style.ALIGNED)
                .withKeywordCase(SqlFormatter.KeywordCase.LOWER)
                .withIndentWidth(2)
                .withIndentJson(false)
                .withEditorFontFamily("JetBrains Mono");
        prefs.save(state);
        assertEquals(state, prefs.load());
    }

    @Test
    void arquivoAntigoComUpperKeywordsFalseViraPreserve() throws Exception {
        Path file = dir.resolve("format.conf");
        Files.writeString(file, "style=RIVER\nupperKeywords=false\n", StandardCharsets.UTF_8);
        FormatPreferences.State state = new FormatPreferences(file).load();
        assertEquals(SqlFormatter.Style.RIVER, state.style());
        assertEquals(SqlFormatter.KeywordCase.PRESERVE, state.keywordCase());
        assertEquals(SqlFormatter.DEFAULT_INDENT, state.indentWidth());
    }

    @Test
    void recuoInvalidoVoltaParaOPadrao() throws Exception {
        Path file = dir.resolve("format.conf");
        Files.writeString(file, "indentWidth=7\n", StandardCharsets.UTF_8);
        assertEquals(SqlFormatter.DEFAULT_INDENT, new FormatPreferences(file).load().indentWidth());
    }
}
