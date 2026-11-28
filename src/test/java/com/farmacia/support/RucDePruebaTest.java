package com.farmacia.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.farmacia.util.ValidadorRucPeruano;
import org.junit.jupiter.api.Test;

class RucDePruebaTest {

    @Test
    void generaRucsUnicosAceptadosPorElValidadorDeProduccion() {
        String primero = RucDePrueba.generar();
        String segundo = RucDePrueba.generar();

        assertThat(primero).matches("20[0-9]{9}");
        assertThat(ValidadorRucPeruano.esValido(primero)).isTrue();
        assertThat(ValidadorRucPeruano.esValido(segundo)).isTrue();
        assertThat(segundo).isNotEqualTo(primero);
    }
}
