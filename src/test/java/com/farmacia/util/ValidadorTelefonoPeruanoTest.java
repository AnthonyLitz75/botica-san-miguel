package com.farmacia.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ValidadorTelefonoPeruanoTest {

    @Test
    @DisplayName("Acepta teléfonos nacionales de ocho o nueve dígitos con formato y prefijo +51")
    void aceptaNumerosNacionalesYPrefijoPeruano() {
        assertThat(ValidadorTelefonoPeruano.esValido("12345678")).isTrue();
        assertThat(ValidadorTelefonoPeruano.esValido("987 654 321")).isTrue();
        assertThat(ValidadorTelefonoPeruano.esValido("+51 1 234 5678")).isTrue();
        assertThat(ValidadorTelefonoPeruano.esValido("+51 987 654 321")).isTrue();
        assertThat(ValidadorTelefonoPeruano.esValido(null)).isTrue();
        assertThat(ValidadorTelefonoPeruano.esValido("   ")).isTrue();
    }

    @Test
    @DisplayName("Rechaza teléfonos con longitud, caracteres o prefijo internacional no permitidos")
    void rechazaNumerosFueraDeRegla() {
        assertThat(ValidadorTelefonoPeruano.esValido("1234567")).isFalse();
        assertThat(ValidadorTelefonoPeruano.esValido("1234567890")).isFalse();
        assertThat(ValidadorTelefonoPeruano.esValido("1234567890123")).isFalse();
        assertThat(ValidadorTelefonoPeruano.esValido("987abc654")).isFalse();
        assertThat(ValidadorTelefonoPeruano.esValido("+987654321")).isFalse();
    }
}
