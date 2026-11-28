package com.farmacia.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HuellaOperacionInventarioTest {

    @Test
    void calcularEsDeterministaYProduceSha256Hexadecimal() {
        String primera = HuellaOperacionInventario.calcular(
                "SALIDA", 3, null, "Merma", List.of("15", "4"));
        String segunda = HuellaOperacionInventario.calcular(
                "SALIDA", 3, null, "Merma", List.of("15", "4"));

        assertEquals(primera, segunda);
        assertEquals(64, primera.length());
        assertTrue(primera.matches("[0-9a-f]{64}"));
    }

    @Test
    void calcularDistingueCamposYEvitaColisionesPorSeparadores() {
        String primera = HuellaOperacionInventario.calcular(
                "SALIDA", 3, null, "Merma", List.of("a|b", "c"));
        String segunda = HuellaOperacionInventario.calcular(
                "SALIDA", 3, null, "Merma", List.of("a", "b|c"));
        String otroUsuario = HuellaOperacionInventario.calcular(
                "SALIDA", 4, null, "Merma", List.of("a|b", "c"));

        assertNotEquals(primera, segunda);
        assertNotEquals(primera, otroUsuario);
    }
}
