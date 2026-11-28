package com.nureal.ide.dialeto.mysql;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;

import com.nureal.ide.dialeto.PasswordChangeCapability;

class MySqlPasswordChangerTest {

    @Test
    void detectaSenhaExpiradaPeloCodigoOuMensagemMesmoEmbrulhada() {
        assertTrue(MySqlPasswordChanger.isPasswordExpired(new SQLException("x", "HY000", 1862)));
        assertTrue(MySqlPasswordChanger.isPasswordExpired(new SQLException("x", "HY000", 1820)));
        // pool de conexoes embrulha o erro do driver
        RuntimeException pool = new RuntimeException("Failed to initialize pool",
                new SQLException("Your password has expired. To log in you must change it", "HY000", 0));
        assertTrue(MySqlPasswordChanger.isPasswordExpired(new SQLException(pool.getMessage(), pool)));
        // MariaDB
        assertTrue(MySqlPasswordChanger.isPasswordExpired(
                new SQLException("You must SET PASSWORD before executing this statement")));
        assertFalse(MySqlPasswordChanger.isPasswordExpired(new SQLException("Access denied for user", "28000", 1045)));
        assertFalse(MySqlPasswordChanger.isPasswordExpired(null));
    }

    @Test
    void literalEscapaAspasEBarraConformeOModo() {
        assertEquals("'it''s'", MySqlPasswordChanger.literal("it's", true));
        assertEquals("'a\\b'", MySqlPasswordChanger.literal("a\\b", true));
        assertEquals("'a\\\\b'", MySqlPasswordChanger.literal("a\\b", false));
        assertEquals("'x''\\\\'", MySqlPasswordChanger.literal("x'\\", false));
    }

    @Test
    void dialetoSuportaTrocaETentaNaOrdemCerta() {
        MySqlDialect d = new MySqlDialect();
        assertTrue(d.supportsOwnPasswordChange());
        assertTrue(PasswordChangeCapability.looksLikeAuthFailure(new SQLException("Access denied", "28000", 1045)));
        assertTrue(PasswordChangeCapability.looksLikeAuthFailure(
                new SQLException("FATAL: password authentication failed for user", "28P01")));
        assertFalse(PasswordChangeCapability.looksLikeAuthFailure(new SQLException("Communications link failure", "08S01")));
    }
}
