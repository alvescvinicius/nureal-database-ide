package com.nureal.ide.janela;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.KeyStroke;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShortcutPreferencesTest {

    @Test
    void gravaELeAtalhosTrocadosERemovidos(@TempDir Path dir) throws IOException {
        ShortcutPreferences prefs = new ShortcutPreferences(dir.resolve("shortcuts.conf"));
        Map<String, KeyStroke> overrides = new LinkedHashMap<>();
        overrides.put("editorFocus", KeyStroke.getKeyStroke("control shift 9"));
        overrides.put("results", null);

        prefs.save(overrides);
        Map<String, KeyStroke> loaded = prefs.load();

        assertEquals(KeyStroke.getKeyStroke("control shift 9"), loaded.get("editorFocus"));
        assertTrue(loaded.containsKey("results"));
        assertNull(loaded.get("results"));
    }

    @Test
    void arquivoInexistenteNaoTrocaNada(@TempDir Path dir) throws IOException {
        assertTrue(new ShortcutPreferences(dir.resolve("shortcuts.conf")).load().isEmpty());
    }

    @Test
    void teclaInvalidaEIgnorada(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("shortcuts.conf");
        Files.writeString(file, "editorFocus=tecla que nao existe\nsave=ctrl pressed S\n");

        Map<String, KeyStroke> loaded = new ShortcutPreferences(file).load();

        assertEquals(1, loaded.size());
        assertEquals(KeyStroke.getKeyStroke("control S"), loaded.get("save"));
    }
}
