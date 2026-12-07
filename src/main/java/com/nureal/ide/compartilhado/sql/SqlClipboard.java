package com.nureal.ide.compartilhado.sql;

import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;

/**
 * Area de transferencia "consciente de SQL": a grade de resultados copia o
 * texto puro (o que qualquer outro programa recebe ao colar) E, junto, a
 * versao pronta para SQL — {@code 'KNCR11'}, {@code 42}, {@code NULL} ou
 * {@code 'A', 'B', 'C'} para varias linhas de uma coluna. Ao colar no editor
 * SQL a IDE usa a versao SQL (pedido do usuario: "copiar um texto do
 * resultado e colar no SQL ja tem que colocar entre aspas"); fora da IDE
 * nada muda.
 */
public final class SqlClipboard {

    /** Formato proprio da IDE (so ela le); nao se confunde com o texto puro. */
    public static final DataFlavor SQL_LITERAL = new DataFlavor(
            "application/x-nureal-sql-literal; class=java.lang.String", "Valor SQL");

    private SqlClipboard() {
    }

    /** Copia {@code plain} para todos e, para o editor SQL, {@code sqlLiteral} (pode ser {@code null}). */
    public static void copy(String plain, String sqlLiteral) {
        Clipboard cb = Toolkit.getDefaultToolkit().getSystemClipboard();
        cb.setContents(sqlLiteral == null ? new StringSelection(plain) : new Selection(plain, sqlLiteral), null);
    }

    /** Versao SQL do que esta na area de transferencia, se foi a grade da IDE que copiou; senao {@code null}. */
    public static String sqlLiteralOrNull() {
        try {
            Transferable t = Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
            if (t != null && t.isDataFlavorSupported(SQL_LITERAL)) {
                return (String) t.getTransferData(SQL_LITERAL);
            }
        } catch (Exception ignored) {
            // area de transferencia ocupada/indisponivel: cola o texto puro
        }
        return null;
    }

    /**
     * Valor da grade como literal SQL: {@code NULL}, numero sem aspas,
     * booleano como 1/0 e o resto entre aspas simples (aspas internas
     * dobradas).
     */
    public static String literal(Object v) {
        if (v == null) {
            return "NULL";
        }
        if (v instanceof java.math.BigDecimal bd) {
            return bd.toPlainString();
        }
        if (v instanceof Number) {
            return v.toString();
        }
        if (v instanceof Boolean b) {
            return b ? "1" : "0";
        }
        return "'" + v.toString().replace("'", "''") + "'";
    }

    /**
     * {@code true} se o cursor esta DENTRO de uma string SQL na linha (numero
     * impar de aspas simples antes dele) — ai o colar usa o texto puro, para
     * nao gerar {@code ''valor''}.
     */
    public static boolean insideStringLiteral(String lineBeforeCaret) {
        int quotes = 0;
        for (int i = 0; i < lineBeforeCaret.length(); i++) {
            if (lineBeforeCaret.charAt(i) == '\'') {
                quotes++;
            }
        }
        return quotes % 2 == 1;
    }

    private record Selection(String plain, String sql) implements Transferable {
        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[] { SQL_LITERAL, DataFlavor.stringFlavor };
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return SQL_LITERAL.equals(flavor) || DataFlavor.stringFlavor.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (SQL_LITERAL.equals(flavor)) {
                return sql;
            }
            if (DataFlavor.stringFlavor.equals(flavor)) {
                return plain;
            }
            throw new UnsupportedFlavorException(flavor);
        }
    }
}
