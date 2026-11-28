package com.nureal.ide.resultados.exportacao;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Leitura/escrita minima de CSV (RFC4180-ish): aspas duplas delimitam um
 * campo com o proprio delimitador ou aspas dentro dele; {@code ""} dentro de
 * um campo entre aspas escapa uma aspa literal.
 * <p>
 * {@link #readAll} aceita campos entre aspas com quebras de
 * linha internas (como os gerados pela propria exportacao de CSV da grade),
 * ignora o BOM UTF-8 que o Excel grava e detecta o separador (virgula,
 * ponto e virgula ou TAB) pela linha de cabecalho.
 */
public final class CsvUtil {

    private CsvUtil() {
    }

    /**
     * Le um CSV completo: cada elemento e uma linha (lista de campos). Linhas
     * totalmente vazias sao descartadas. O separador e detectado pela
     * primeira linha (ver {@link #detectDelimiter}).
     */
    public static List<List<String>> readAll(Reader reader) throws IOException {
        String text = readFully(reader);
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
            text = text.substring(1); // BOM UTF-8 gravado pelo Excel
        }
        int firstBreak = text.indexOf('\n');
        char delimiter = detectDelimiter(firstBreak < 0 ? text : text.substring(0, firstBreak));

        List<List<String>> rows = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == delimiter) {
                fields.add(current.toString());
                current.setLength(0);
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                endRow(rows, fields, current);
                fields = new ArrayList<>();
            } else {
                current.append(c);
            }
        }
        endRow(rows, fields, current);
        return rows;
    }

    /** Separador mais frequente (fora de aspas) na linha de cabecalho entre virgula, ponto e virgula e TAB. */
    public static char detectDelimiter(String headerLine) {
        int commas = 0;
        int semicolons = 0;
        int tabs = 0;
        boolean inQuotes = false;
        for (int i = 0; i < headerLine.length(); i++) {
            char c = headerLine.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (c == ',') {
                    commas++;
                } else if (c == ';') {
                    semicolons++;
                } else if (c == '\t') {
                    tabs++;
                }
            }
        }
        if (semicolons > commas && semicolons >= tabs) {
            return ';';
        }
        if (tabs > commas && tabs > semicolons) {
            return '\t';
        }
        return ',';
    }

    private static void endRow(List<List<String>> rows, List<String> fields, StringBuilder current) {
        fields.add(current.toString());
        current.setLength(0);
        boolean blank = fields.size() == 1 && fields.get(0).isEmpty();
        if (!blank) {
            rows.add(fields);
        }
    }

    private static String readFully(Reader reader) throws IOException {
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[8192];
        int n;
        while ((n = reader.read(buf)) != -1) {
            sb.append(buf, 0, n);
        }
        return sb.toString();
    }
}
