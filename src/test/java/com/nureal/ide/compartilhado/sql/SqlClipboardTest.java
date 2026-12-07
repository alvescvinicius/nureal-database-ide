package com.nureal.ide.compartilhado.sql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class SqlClipboardTest {

    @Test
    void literalPorTipo() {
        assertEquals("'KNCR11'", SqlClipboard.literal("KNCR11"));
        assertEquals("'O''Neil'", SqlClipboard.literal("O'Neil"));
        assertEquals("NULL", SqlClipboard.literal(null));
        assertEquals("42", SqlClipboard.literal(42));
        assertEquals("1000", SqlClipboard.literal(new BigDecimal("1E+3")));
        assertEquals("1", SqlClipboard.literal(Boolean.TRUE));
    }

    @Test
    void cursorDentroDeAspasColaTextoPuro() {
        assertTrue(SqlClipboard.insideStringLiteral("WHERE x = '"));
        assertEquals(false, SqlClipboard.insideStringLiteral("WHERE x IN ('A', "));
        assertEquals(false, SqlClipboard.insideStringLiteral("WHERE x = 'it''s' AND y = "));
    }
}
