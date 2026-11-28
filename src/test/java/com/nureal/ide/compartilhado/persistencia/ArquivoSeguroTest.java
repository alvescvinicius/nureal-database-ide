package com.nureal.ide.compartilhado.persistencia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArquivoSeguroTest {

    @TempDir
    Path dir;

    @Test
    void gravaCriandoAPastaESemSobrarTemporario() throws Exception {
        Path file = dir.resolve("sub/pasta/conf.txt");
        ArquivoSeguro.write(file, "a=1\nb=2\n");
        assertEquals(List.of("a=1", "b=2"), ArquivoSeguro.readLines(file));
        ArquivoSeguro.write(file, "c=3\n");
        assertEquals(List.of("c=3"), ArquivoSeguro.readLines(file));
        try (var files = Files.list(file.getParent())) {
            assertEquals(1, files.count(), "nao pode sobrar arquivo temporario");
        }
    }

    @Test
    void leituraToleraBytesInvalidosBomECrlf() throws Exception {
        Path file = dir.resolve("win.conf");
        byte[] bytes = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF, 'a', '=', (byte) 0xE9, '\r', '\n', 'b', '=', '2' };
        Files.write(file, bytes);
        List<String> lines = ArquivoSeguro.readLines(file);
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).startsWith("a="));
        assertEquals("b=2", lines.get(1));
    }

    @Test
    void arquivoInexistenteViraListaVazia() throws Exception {
        assertTrue(ArquivoSeguro.readLines(dir.resolve("nada.conf")).isEmpty());
    }

    @Test
    void preservaCopiaSemSobrescreverAsAnteriores() throws Exception {
        Path file = dir.resolve("connections.conf");
        Files.writeString(file, "original");
        Path c1 = ArquivoSeguro.preserve(file, "ilegivel");
        Path c2 = ArquivoSeguro.preserve(file, "ilegivel");
        assertNotNull(c1);
        assertNotNull(c2);
        assertTrue(!c1.equals(c2));
        assertEquals("original", Files.readString(c1));
    }

    @Test
    void backupRotativoGuardaAVersaoAnterior() throws Exception {
        Path file = dir.resolve("queries.conf");
        ArquivoSeguro.write(file, "v1");
        ArquivoSeguro.keepBackup(file);
        ArquivoSeguro.write(file, "v2");
        assertEquals("v1", Files.readString(ArquivoSeguro.backupOf(file)));
        assertEquals("v2", Files.readString(file));
    }
}
