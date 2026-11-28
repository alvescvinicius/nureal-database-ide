package com.nureal.ide.resultados.edicao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import com.nureal.ide.dialeto.DatabaseDialect;

/**
 * Valor de celula como LITERAL SQL, para o script gerado das alteracoes da
 * grade ("Gerar SQL", ver {@link SqlGridPersistenceEngine#script}). Na
 * gravacao de verdade os valores vao por parametro ({@code ?}); aqui viram
 * texto, entao cada tipo precisa sair valido no banco da conexao:
 * <ul>
 * <li>texto: aspas simples dobradas; no MySQL a barra invertida tambem e
 * escapada (modo padrao do servidor);</li>
 * <li>numeros sem notacao cientifica; booleanos TRUE/FALSE (aceitos por
 * MySQL, PostgreSQL e SQLite);</li>
 * <li>data/hora no formato ISO que os tres bancos aceitam;</li>
 * <li>binario em hexadecimal ({@code X'..'}; no PostgreSQL {@code '\x..'::bytea}).</li>
 * </ul>
 */
public final class SqlLiteral {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private SqlLiteral() {
    }

    public static String of(Object value, DatabaseDialect dialect) {
        String db = (dialect != null) ? dialect.id() : "";
        if (value == null) {
            return "NULL";
        }
        if (value instanceof BigDecimal bd) {
            return bd.toPlainString();
        }
        if (value instanceof Double d && (d.isNaN() || d.isInfinite())) {
            return quote(d.toString(), db);
        }
        if (value instanceof Float f && (f.isNaN() || f.isInfinite())) {
            return quote(f.toString(), db);
        }
        if (value instanceof Number) {
            return value.toString();
        }
        if (value instanceof Boolean b) {
            return b ? "TRUE" : "FALSE";
        }
        if (value instanceof byte[] bytes) {
            return hex(bytes, db);
        }
        if (value instanceof java.sql.Timestamp ts) {
            return "'" + dateTime(ts.toLocalDateTime()) + "'";
        }
        if (value instanceof LocalDateTime ldt) {
            return "'" + dateTime(ldt) + "'";
        }
        if (value instanceof OffsetDateTime odt) {
            return "'" + dateTime(odt.toLocalDateTime()) + odt.getOffset() + "'";
        }
        if (value instanceof ZonedDateTime zdt) {
            return "'" + dateTime(zdt.toLocalDateTime()) + zdt.getOffset() + "'";
        }
        if (value instanceof java.sql.Date d) {
            return "'" + d.toLocalDate() + "'";
        }
        if (value instanceof LocalDate ld) {
            return "'" + ld + "'";
        }
        if (value instanceof java.sql.Time t) {
            return "'" + t.toLocalTime() + "'";
        }
        if (value instanceof LocalTime lt) {
            return "'" + lt + "'";
        }
        return quote(value.toString(), db);
    }

    /** "2026-11-28 15:04:05" com fracao so quando existe (sem o ".0" do Timestamp). */
    private static String dateTime(LocalDateTime v) {
        String base = v.format(DATE_TIME);
        int nanos = v.getNano();
        if (nanos == 0) {
            return base;
        }
        String frac = String.format("%09d", nanos).replaceAll("0+$", "");
        return base + "." + frac;
    }

    private static String quote(String text, String db) {
        String v = text.replace("'", "''");
        if ("mysql".equals(db)) {
            v = v.replace("\\", "\\\\");
        }
        return "'" + v + "'";
    }

    private static String hex(byte[] bytes, String db) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return "postgresql".equals(db) ? "'\\x" + sb + "'::bytea" : "X'" + sb + "'";
    }
}
