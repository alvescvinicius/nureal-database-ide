package com.nureal.ide.janela;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UiPreferencesTest {

    @Test
    void gravaELeOEstadoDoPainelLateral(@TempDir Path dir) throws IOException {
        UiPreferences prefs = new UiPreferences(dir.resolve("ui.conf"));
        UiPreferences.State state = new UiPreferences.State(true, false, 3, true, false, 90, 2,
                "WINDOW", "historico", false, 420, new Rectangle(1500, 130, 410, 870), new Dimension(380, 600),
                true);

        prefs.save(state);

        assertEquals(state, prefs.load());
    }

    @Test
    void arquivoAntigoSemPainelLateralUsaOsPadroes(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("ui.conf");
        Files.writeString(file, "sidebarOnRight=true\nzoomIndex=1\n");

        UiPreferences.State state = new UiPreferences(file).load();

        assertEquals(true, state.sidebarOnRight());
        assertEquals("DOCKED", state.sidePanelMode());
        assertEquals("objetos", state.sidePanelSection());
        assertEquals(true, state.sidePanelOpen());
        assertEquals(UiPreferences.DEFAULT_SIDE_PANEL_WIDTH, state.sidePanelWidth());
        assertNull(state.sidePanelWindowBounds());
        assertNull(state.sidePanelFloatingSize());
        assertEquals(false, state.environmentFrame());
    }

    @Test
    void valorCorrompidoDeJanelaEIgnorado(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("ui.conf");
        Files.writeString(file, "sidePanelWindowBounds=abc,1\nsidePanelFloatingSize=0,300\n");

        UiPreferences.State state = new UiPreferences(file).load();

        assertNull(state.sidePanelWindowBounds());
        assertNull(state.sidePanelFloatingSize());
    }
}
