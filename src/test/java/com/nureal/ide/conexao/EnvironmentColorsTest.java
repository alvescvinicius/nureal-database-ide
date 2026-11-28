package com.nureal.ide.conexao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EnvironmentColorsTest {

    @TempDir
    Path dir;

    @Test
    void corEscolhidaSubstituiAPadraoESobrevivaAoRecarregar() throws Exception {
        Path file = dir.resolve("env-colors.conf");
        Files.writeString(file, "PRODUCTION=#E07A2F\nSTAGING=lixo\n# comentario\n");
        EnvironmentColors.load(file);
        try {
            assertEquals(new Color(0xE07A2F), Environment.PRODUCTION.color());
            assertTrue(EnvironmentColors.isCustom(Environment.PRODUCTION));
            assertEquals(Environment.STAGING.defaultColor(), Environment.STAGING.color(), "valor invalido = padrao");
            assertFalse(EnvironmentColors.isCustom(Environment.DEVELOPMENT));

            Path copy = dir.resolve("copia.conf");
            EnvironmentColors.save(copy);
            EnvironmentColors.load(copy);
            assertEquals(new Color(0xE07A2F), Environment.PRODUCTION.color());
        } finally {
            EnvironmentColors.load(dir.resolve("nao-existe.conf"));
        }
        assertEquals(Environment.PRODUCTION.defaultColor(), Environment.PRODUCTION.color());
    }

    @Test
    void hexValidoEInvalido() {
        assertEquals(new Color(0x3B82C4), EnvironmentColors.parseColor(" #3b82c4 "));
        assertEquals(new Color(0x3B82C4), EnvironmentColors.parseColor("3B82C4"));
        assertNull(EnvironmentColors.parseColor("#12345"));
        assertNull(EnvironmentColors.parseColor("vermelho"));
        assertEquals("#E06C6C", EnvironmentColors.toHex(new Color(0xE06C6C)));
    }
}
