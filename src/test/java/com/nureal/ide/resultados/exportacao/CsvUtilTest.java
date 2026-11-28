package com.nureal.ide.resultados.exportacao;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;

import org.junit.jupiter.api.Test;

class CsvUtilTest {

    @Test
    void leVirgulaComAspasEQuebraDeLinhaInterna() throws IOException {
        List<List<String>> rows = CsvUtil.readAll(new StringReader(
                "id,descricao\r\n1,\"linha 1\nlinha 2\"\r\n2,\"tem, virgula e \"\"aspas\"\"\"\r\n"));
        assertEquals(List.of(List.of("id", "descricao"),
                List.of("1", "linha 1\nlinha 2"),
                List.of("2", "tem, virgula e \"aspas\"")), rows);
    }

    @Test
    void detectaPontoEVirgulaEIgnoraBomDoExcel() throws IOException {
        List<List<String>> rows = CsvUtil.readAll(new StringReader("﻿nome;valor\nAna;1,50\n\n"));
        assertEquals(List.of(List.of("nome", "valor"), List.of("Ana", "1,50")), rows);
    }

    @Test
    void detectaTab() {
        assertEquals('\t', CsvUtil.detectDelimiter("a\tb\tc"));
        assertEquals(',', CsvUtil.detectDelimiter("\"a;b\",c"));
    }
}
