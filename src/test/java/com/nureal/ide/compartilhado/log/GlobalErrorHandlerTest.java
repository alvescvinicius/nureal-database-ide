package com.nureal.ide.compartilhado.log;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GlobalErrorHandlerTest {

    @Test
    void mesmoErroEmSequenciaAvisaUmaVezSo() {
        RuntimeException ex = new IllegalStateException("repete-" + System.nanoTime());
        assertTrue(GlobalErrorHandler.shouldNotify(ex));
        assertTrue(!GlobalErrorHandler.shouldNotify(ex));
        assertTrue(GlobalErrorHandler.shouldNotify(new IllegalStateException("outro-" + System.nanoTime())));
    }

    @Test
    void mensagemCurtaComOndeEstaoLog() {
        String msg = GlobalErrorHandler.userMessage(new RuntimeException("x".repeat(500)));
        assertTrue(msg.length() < 300, msg);
        assertTrue(msg.contains("nureal-ide.log"));
        assertTrue(GlobalErrorHandler.userMessage(new OutOfMemoryError()).contains("Memoria"));
        assertTrue(GlobalErrorHandler.userMessage(new NullPointerException()).contains("NullPointerException"));
    }

    @Test
    void tratadorNuncaLancaExcecao() {
        GlobalErrorHandler.setNotifier(m -> {
            throw new IllegalStateException("notificador quebrado");
        });
        GlobalErrorHandler.handle(Thread.currentThread(), new RuntimeException("teste"));
        GlobalErrorHandler.handle(null, null);
        GlobalErrorHandler.setNotifier(null);
    }
}
