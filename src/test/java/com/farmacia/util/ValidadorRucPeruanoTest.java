package com.farmacia.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ValidadorRucPeruanoTest {

    @Test
    @DisplayName("Acepta RUC peruano con prefijo y dígito de control válidos")
    void aceptaRucValido() {
        assertThat(ValidadorRucPeruano.esValido("20100070970")).isTrue();
    }

    @Test
    @DisplayName("Rechaza RUC con dígito de control o prefijo inválidos")
    void rechazaRucInvalido() {
        assertThat(ValidadorRucPeruano.esValido("20100070971")).isFalse();
        assertThat(ValidadorRucPeruano.esValido("34324343234")).isFalse();
        assertThat(ValidadorRucPeruano.esValido("2010007097")).isFalse();
        assertThat(ValidadorRucPeruano.esValido(null)).isFalse();
    }
}
