package com.nureal.ide.resultados.exportacao;

import com.nureal.ide.compartilhado.ui.Avisos;

import javax.swing.JOptionPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.table.TableModel;
import java.awt.Component;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Exportacao de CSV e JSON da grade de resultados — sem nenhuma dependencia
 * externa nova (Excel ja tem seu proprio exportador em
 * {@code modulos.backupexportacao.infraestrutura.ExcelExporter}; aqui e so texto puro).
 *
 * Sempre le atraves do {@link JTable} (indices de VIEW), portanto respeita a
 * ordenacao e o filtro aplicados no momento — o que o usuario ve na tela e
 * exatamente o que sai no arquivo/clipboard.
 */
public final class GridExporter {

    private GridExporter() {
    }

    /** Formato de arquivo de {@link #exportInBackground}. */
    public enum Format {
        CSV, JSON
    }

    /**
     * Foto do que esta VISIVEL na grade (ordem/filtro/colunas atuais),
     * convertida para indices do MODELO — tirada na EDT, para que a gravacao
     * possa rodar em outra thread lendo so o modelo.
     */
    public record GridSnapshot(TableModel model, int[] rows, int[] cols, String[] headers) {

        public static GridSnapshot of(JTable table) {
            int[] rows = new int[table.getRowCount()];
            for (int i = 0; i < rows.length; i++) {
                rows[i] = table.convertRowIndexToModel(i);
            }
            int[] cols = new int[table.getColumnCount()];
            String[] headers = new String[cols.length];
            for (int i = 0; i < cols.length; i++) {
                cols[i] = table.convertColumnIndexToModel(i);
                headers[i] = table.getColumnName(i);
            }
            return new GridSnapshot(table.getModel(), rows, cols, headers);
        }
    }

    /** Exporta TODAS as linhas/colunas visiveis (view) para um arquivo CSV. */
    public static void exportCsv(JTable table, Path file) throws IOException {
        write(GridSnapshot.of(table), Format.CSV, file);
    }

    /** Exporta TODAS as linhas/colunas visiveis (view) para um arquivo JSON (array de objetos). */
    public static void exportJson(JTable table, Path file) throws IOException {
        write(GridSnapshot.of(table), Format.JSON, file);
    }

    /**
     * Exporta o que esta visivel na grade gravando LINHA A LINHA, fora da
     * thread da interface. Antes o arquivo inteiro era montado numa unica
     * String na EDT: com centenas de milhares de linhas a janela congelava
     * durante a exportacao e a memoria dobrava (grade + texto do arquivo).
     * {@code status} recebe as mensagens para a barra de status;
     * {@code dialogParent} centraliza o aviso de erro.
     */
    public static void exportInBackground(JTable table, Path file, Format format, Consumer<String> status,
            Component dialogParent) {
        GridSnapshot snapshot = GridSnapshot.of(table);
        status.accept(" Exportando " + snapshot.rows().length + " linha(s) para " + file.getFileName() + "...");
        com.nureal.ide.compartilhado.concorrencia.AppExecutors.LOCAL_IO.execute(new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws IOException {
                write(snapshot, format, file);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                    status.accept(" Exportado: " + file.toAbsolutePath());
                } catch (Exception ex) {
                    Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
                    status.accept(" Erro ao exportar");
                    Avisos.mensagem(dialogParent, "Falha ao exportar: " + cause.getMessage(), "Exportar",
                            JOptionPane.ERROR_MESSAGE);
                }
            }
        });
    }

    /** Grava {@code snapshot} em {@code file}, uma linha por vez (pode rodar fora da EDT). */
    public static void write(GridSnapshot snapshot, Format format, Path file) throws IOException {
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            if (format == Format.CSV) {
                writeCsv(snapshot, w);
            } else {
                writeJson(snapshot, w);
            }
        }
    }

    static void writeCsv(GridSnapshot snap, Writer w) throws IOException {
        for (int c = 0; c < snap.cols().length; c++) {
            if (c > 0) {
                w.write(',');
            }
            w.write(csvEscape(snap.headers()[c]));
        }
        w.write('\n');
        for (int row : snap.rows()) {
            for (int c = 0; c < snap.cols().length; c++) {
                if (c > 0) {
                    w.write(',');
                }
                w.write(csvEscape(textOf(snap.model().getValueAt(row, snap.cols()[c]))));
            }
            w.write('\n');
        }
    }

    static void writeJson(GridSnapshot snap, Writer w) throws IOException {
        w.write("[\n");
        int[] rows = snap.rows();
        for (int r = 0; r < rows.length; r++) {
            w.write("  {");
            for (int c = 0; c < snap.cols().length; c++) {
                if (c > 0) {
                    w.write(", ");
                }
                w.write('"');
                w.write(jsonEscape(snap.headers()[c]));
                w.write("\": ");
                w.write(jsonValue(snap.model().getValueAt(rows[r], snap.cols()[c])));
            }
            w.write('}');
            w.write(r < rows.length - 1 ? ",\n" : "\n");
        }
        w.write(']');
    }

    /**
     * Texto de um valor para arquivo/area de transferencia. {@code byte[]}
     * vira hexadecimal ({@code 0x...}) — {@code toString()} de um array dava
     * "[B@1b6d3586", lixo sem relacao com o conteudo.
     */
    public static String textOf(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof byte[] bytes) {
            StringBuilder sb = new StringBuilder(2 + bytes.length * 2).append("0x");
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        }
        return v.toString();
    }

    /**
     * Texto separado por TAB (sem nenhum escape — e o formato que a area de
     * transferencia do Windows/Excel entende para colar em celulas) das
     * linhas/colunas informadas (indices de VIEW). Usado pelas copias
     * "linha"/"selecao com cabecalho" — deliberadamente SEPARADO de
     * {@link #toCsv}, que usa virgula e aspas: substituir virgulas por TAB
     * num CSV ja escapado corromperia valores que contenham virgula.
     */
    public static String toTabSeparated(JTable table, int[] rows, int[] cols, boolean withHeader) {
        StringBuilder sb = new StringBuilder();
        if (withHeader) {
            for (int c = 0; c < cols.length; c++) {
                if (c > 0) {
                    sb.append('\t');
                }
                sb.append(table.getColumnName(cols[c]));
            }
            sb.append('\n');
        }
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < cols.length; c++) {
                if (c > 0) {
                    sb.append('\t');
                }
                sb.append(textOf(table.getValueAt(rows[r], cols[c])));
            }
            if (r < rows.length - 1) {
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    /** CSV (separador virgula, aspas quando necessario) das linhas/colunas informadas (indices de VIEW). */
    public static String toCsv(JTable table, int[] rows, int[] cols, boolean withHeader) {
        StringBuilder sb = new StringBuilder();
        if (withHeader) {
            for (int c = 0; c < cols.length; c++) {
                if (c > 0) {
                    sb.append(',');
                }
                sb.append(csvEscape(table.getColumnName(cols[c])));
            }
            sb.append('\n');
        }
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < cols.length; c++) {
                if (c > 0) {
                    sb.append(',');
                }
                sb.append(csvEscape(textOf(table.getValueAt(rows[r], cols[c]))));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /** JSON (array de objetos {@code {"coluna": valor}}) das linhas/colunas informadas (indices de VIEW). */
    public static String toJson(JTable table, int[] rows, int[] cols) {
        StringBuilder sb = new StringBuilder("[\n");
        for (int r = 0; r < rows.length; r++) {
            sb.append("  {");
            for (int c = 0; c < cols.length; c++) {
                if (c > 0) {
                    sb.append(", ");
                }
                sb.append('"').append(jsonEscape(table.getColumnName(cols[c]))).append("\": ");
                sb.append(jsonValue(table.getValueAt(rows[r], cols[c])));
            }
            sb.append('}');
            sb.append(r < rows.length - 1 ? ",\n" : "\n");
        }
        sb.append(']');
        return sb.toString();
    }

    private static String csvEscape(String s) {
        boolean needsQuotes = s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r");
        String escaped = s.replace("\"", "\"\"");
        return needsQuotes ? "\"" + escaped + "\"" : escaped;
    }

    private static String jsonValue(Object raw) {
        if (raw == null) {
            return "null";
        }
        if (raw instanceof Number || raw instanceof Boolean) {
            return raw.toString();
        }
        return '"' + jsonEscape(textOf(raw)) + '"';
    }

    private static String jsonEscape(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        // demais caracteres de controle: invalidos crus em JSON
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        return sb.toString();
    }
}
