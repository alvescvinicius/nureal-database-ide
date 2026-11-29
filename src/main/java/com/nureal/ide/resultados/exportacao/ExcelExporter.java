package com.nureal.ide.resultados.exportacao;
import com.nureal.ide.ferramentas.backup.TabelaExportavel;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Exporta um ou mais TableModel para um arquivo .xlsx.
 * Cada TableSheet vira uma aba (planilha) no mesmo arquivo, como no PL/SQL Developer.
 *
 * Usa SXSSF (escrita em streaming) para manter o uso de memoria baixo mesmo com
 * muitos registros.
 */
public final class ExcelExporter {

    /** Uma aba a ser escrita: nome + dados. */
    public record TableSheet(String name, TabelaExportavel model) {
    }

    private ExcelExporter() {
    }

    /** Limite de linhas de uma planilha .xlsx (inclui a linha de cabecalho). */
    static final int MAX_SHEET_ROWS = 1_048_576;

    /** Limite de caracteres de uma celula do Excel — acima disso o POI recusa o valor e a exportacao inteira falhava. */
    static final int MAX_CELL_CHARS = 32_767;

    /** Marca anexada ao texto cortado em {@link #MAX_CELL_CHARS}. */
    static final String CUT_MARK = " [...cortado: limite de celula do Excel]";

    /** Numeros com mais digitos significativos que isto perdem precisao como "numero" no Excel (double). */
    private static final int MAX_EXACT_DIGITS = 15;

    @SuppressWarnings("deprecation")
	public static void export(List<TableSheet> sheets, File file) throws IOException {
        SXSSFWorkbook wb = new SXSSFWorkbook(100);
        try {
            CellStyle headerStyle = headerStyle(wb);
            Set<String> usedNames = new HashSet<>();

            if (sheets.isEmpty()) {
                wb.createSheet("Vazio");
            }
            for (TableSheet ts : sheets) {
                writeModel(wb, ts.name(), ts.model(), headerStyle, usedNames);
            }

            try (FileOutputStream out = new FileOutputStream(file)) {
                wb.write(out);
            }
        } finally {
            // Sempre (tambem quando a gravacao falha): o SXSSF deixa um arquivo
            // temporario por planilha no disco ate o dispose().
            wb.dispose();
            wb.close();
        }
    }

    /**
     * Escreve o modelo numa (ou mais) planilha(s): passando de
     * {@link #MAX_SHEET_ROWS} linhas, continua em "nome (2)", "nome (3)"...
     * — antes o POI lancava excecao na linha 1.048.577 e nada era salvo.
     */
    private static void writeModel(SXSSFWorkbook wb, String name, TabelaExportavel model, CellStyle headerStyle,
            Set<String> usedNames) {
        int cols = model.colunas();
        int rows = model.linhas();
        int perSheet = MAX_SHEET_ROWS - 1;
        int part = 1;
        int r = 0;
        do {
            String sheetName = (part == 1) ? name : (name == null ? "Resultado" : name) + " (" + part + ")";
            Sheet sheet = wb.createSheet(uniqueName(sheetName, usedNames));
            Row header = sheet.createRow(0);
            for (int c = 0; c < cols; c++) {
                Cell cell = header.createCell(c);
                cell.setCellValue(fitCell(model.nomeColuna(c)));
                cell.setCellStyle(headerStyle);
            }
            int end = Math.min(rows, r + perSheet);
            int rowIndex = 1;
            for (; r < end; r++) {
                Row row = sheet.createRow(rowIndex++);
                for (int c = 0; c < cols; c++) {
                    writeCell(row.createCell(c), model.valor(r, c));
                }
            }
            part++;
        } while (r < rows);
    }

    private static void writeCell(Cell cell, Object value) {
        if (value == null) {
            return; // celula vazia
        }
        if (value instanceof Number number && fitsExactlyAsDouble(number)) {
            cell.setCellValue(number.doubleValue());
        } else if (value instanceof Boolean bool) {
            cell.setCellValue(bool);
        } else {
            // Inclui numeros grandes demais para o double do Excel (ids de 19
            // digitos, valores monetarios com muitas casas): como TEXTO, para
            // nao virarem silenciosamente outro numero.
            cell.setCellValue(fitCell(GridExporter.textOf(value)));
        }
    }

    /** {@code true} se o numero cabe num double sem perder digitos (o que o Excel guarda). */
    static boolean fitsExactlyAsDouble(Number number) {
        if (number instanceof Integer || number instanceof Short || number instanceof Byte
                || number instanceof Float || number instanceof Double) {
            return true;
        }
        if (number instanceof Long l) {
            return Math.abs(l) <= (1L << 53);
        }
        if (number instanceof java.math.BigInteger bi) {
            return bi.bitLength() <= 53;
        }
        if (number instanceof java.math.BigDecimal bd) {
            return bd.stripTrailingZeros().precision() <= MAX_EXACT_DIGITS;
        }
        return true;
    }

    static String fitCell(String text) {
        if (text == null || text.length() <= MAX_CELL_CHARS) {
            return text;
        }
        return text.substring(0, MAX_CELL_CHARS - CUT_MARK.length()) + CUT_MARK;
    }

    private static CellStyle headerStyle(SXSSFWorkbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    /** Nome de aba valido (sem caracteres proibidos, <= 31 chars) e unico no arquivo. */
    private static String uniqueName(String raw, Set<String> used) {
        String safe = WorkbookUtil.createSafeSheetName(raw == null ? "Resultado" : raw);
        int n = 1;
        while (used.contains(safe.toLowerCase(Locale.ROOT))) {
            String suffix = "_" + (++n);
            String base = WorkbookUtil.createSafeSheetName(raw == null ? "Resultado" : raw);
            if (base.length() + suffix.length() > 31) {
                base = base.substring(0, 31 - suffix.length());
            }
            safe = base + suffix;
        }
        used.add(safe.toLowerCase(Locale.ROOT));
        return safe;
    }
}
