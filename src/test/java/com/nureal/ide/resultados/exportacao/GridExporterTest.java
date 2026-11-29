package com.nureal.ide.resultados.exportacao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringWriter;

import javax.swing.table.DefaultTableModel;

import org.junit.jupiter.api.Test;

/** Gravacao em streaming de CSV/JSON (ver {@link GridExporter#write}). */
class GridExporterTest {

    private static GridExporter.GridSnapshot snapshot() {
        DefaultTableModel model = new DefaultTableModel(new Object[] { "id", "txt", "bin" }, 0);
        model.addRow(new Object[] { 1, "a,b\"c", new byte[] { 1, (byte) 0xAB } });
        model.addRow(new Object[] { 2, "x\u0001y", null });
        // ordem da VIEW (ex.: ordenado desc): linha 1 do modelo primeiro
        return new GridExporter.GridSnapshot(model, new int[] { 1, 0 }, new int[] { 0, 1, 2 },
                new String[] { "id", "txt", "bin" });
    }

    @Test
    void csvRespeitaAOrdemDaVisaoEEscapaValores() throws Exception {
        StringWriter out = new StringWriter();
        GridExporter.writeCsv(snapshot(), out);
        assertEquals("id,txt,bin\n2,x\u0001y,\n1,\"a,b\"\"c\",0x01ab\n", out.toString());
    }

    @Test
    void jsonEscapaCaracteresDeControleEBinarioViraHex() throws Exception {
        StringWriter out = new StringWriter();
        GridExporter.writeJson(snapshot(), out);
        String json = out.toString();
        assertTrue(json.contains("\"txt\": \"x\\u0001y\""), json);
        assertTrue(json.contains("\"bin\": \"0x01ab\""), json);
        assertTrue(json.contains("\"bin\": null"), json);
    }

    @Test
    void binarioNaoViraLixoDeToString() {
        assertEquals("0x00ff", GridExporter.textOf(new byte[] { 0, (byte) 0xFF }));
        assertEquals("", GridExporter.textOf(null));
    }
}
