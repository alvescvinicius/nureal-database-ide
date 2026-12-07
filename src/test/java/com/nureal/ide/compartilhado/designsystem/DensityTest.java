package com.nureal.ide.compartilhado.designsystem;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class DensityTest {

    @AfterEach
    void restaura() {
        Density.setCompact(false);
    }

    @Test
    void modoNormalNaoAlteraNada() {
        Density.setCompact(false);
        assertEquals(22, Density.row(22));
        assertEquals(30, Density.pick(30, 24));
    }

    @Test
    void compactoReduzLinhasSemDescerDoMinimoLegivel() {
        Density.setCompact(true);
        assertEquals(19, Density.row(22));
        assertEquals(18, Density.row(18)); // ja no minimo: nao encolhe
        assertEquals(24, Density.row(28));
        assertEquals(24, Density.pick(30, 24));
    }
}
