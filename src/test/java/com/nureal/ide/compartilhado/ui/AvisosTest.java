package com.nureal.ide.compartilhado.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

class AvisosTest {

    @Test
    void causaRaizPegaAMensagemMaisInterna() {
        Exception ex = new RuntimeException("envelope", new IOException("Connection refused"));
        assertEquals("Connection refused", Avisos.causaRaiz(ex));
    }

    @Test
    void causaRaizSemMensagemUsaONomeDaClasse() {
        assertEquals("IllegalStateException", Avisos.causaRaiz(new IllegalStateException()));
    }
}
