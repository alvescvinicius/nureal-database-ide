package com.nureal.ide.conexao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.nureal.ide.dialeto.ProviderType;

class EnvironmentTest {

    @Test
    void conexoesAntigasDeduzemOAmbientePeloNome() {
        assertEquals(Environment.PRODUCTION, Environment.inferFromName("[ prod ] - erp"));
        assertEquals(Environment.PRODUCTION, Environment.inferFromName("ERP Producao"));
        assertEquals(Environment.PRODUCTION, Environment.inferFromName("db-prd-01"));
        assertEquals(Environment.STAGING, Environment.inferFromName("[ hml ] - erp"));
        assertEquals(Environment.STAGING, Environment.inferFromName("Homologacao financeiro"));
        assertEquals(Environment.DEVELOPMENT, Environment.inferFromName("[ dev ] - nureal-crypto-control"));
        assertEquals(Environment.DEVELOPMENT, Environment.inferFromName(null));
    }

    @Test
    void perfilSemAmbienteUsaODeduzidoEComAmbienteRespeitaOEscolhido() {
        ConnectionProfile antigo = new ConnectionProfile("[ prod ] erp", "h", 3306, "s", "u", "", false,
                ProviderType.MYSQL);
        ConnectionProfile escolhido = new ConnectionProfile("[ prod ] erp", "h", 3306, "s", "u", "", false,
                ProviderType.MYSQL, Environment.DEVELOPMENT);
        assertEquals(Environment.PRODUCTION, antigo.environment());
        assertEquals(Environment.DEVELOPMENT, escolhido.environment());
        assertEquals(Environment.DEVELOPMENT, escolhido.withPassword("x").environment());
    }

    @Test
    void parseToleraValoresInvalidos() {
        assertEquals(Environment.STAGING, Environment.parse(" staging "));
        assertNull(Environment.parse("qualquer"));
        assertNull(Environment.parse(null));
    }
}
