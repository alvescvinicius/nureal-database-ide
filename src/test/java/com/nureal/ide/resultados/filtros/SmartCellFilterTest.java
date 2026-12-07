package com.nureal.ide.resultados.filtros;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

/** Regras do filtro inteligente da grade — ver SmartCellFilter. */
class SmartCellFilterTest {

    @Test
    void textoProcuraSemDiferenciarCaixa() {
        Predicate<String> p = SmartCellFilter.buildPredicate("SILVA");
        assertTrue(p.test("José da Silva"));
        assertFalse(p.test("Souza"));
    }

    @Test
    void prefixoESufixo() {
        assertTrue(SmartCellFilter.buildPredicate("^jos").test("José"));
        assertFalse(SmartCellFilter.buildPredicate("^jos").test("Ajose"));
        assertTrue(SmartCellFilter.buildPredicate("va$").test("SILVA"));
    }

    @Test
    void comparaDatasEmQualquerFormatoAceito() {
        Predicate<String> p = SmartCellFilter.buildPredicate(">= 2026-06-01");
        assertTrue(p.test("2026-06-01"));
        assertTrue(p.test("2026-06-01 10:00:00"));
        assertTrue(p.test("15/07/2026"));
        assertFalse(p.test("2025-12-31"));
    }

    @Test
    void comparaNumerosInclusiveFormatoBrasileiro() {
        assertTrue(SmartCellFilter.buildPredicate("> 100").test("1.234,56"));
        assertFalse(SmartCellFilter.buildPredicate("> 100").test("99.5"));
    }

    @Test
    void intervalo() {
        Predicate<String> p = SmartCellFilter.buildPredicate("2026-01-01..2026-06-30");
        assertTrue(p.test("2026-03-10"));
        assertFalse(p.test("2026-07-01"));
    }

    @Test
    void nuloENaoNulo() {
        assertTrue(SmartCellFilter.buildPredicate("NULL").test(""));
        assertTrue(SmartCellFilter.buildPredicate("NOT NULL").test("x"));
    }
}
