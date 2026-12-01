package com.farmacia.estructuras;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PilaDeshacerTest {
    @Test
    void desapilaEnOrdenLifo() {
        var pila = new PilaDeshacer<String>();
        pila.apilar("agregar");
        pila.apilar("retirar");
        assertEquals("retirar", pila.desapilar().orElseThrow());
        assertEquals("agregar", pila.desapilar().orElseThrow());
        assertTrue(pila.estaVacia());
    }

    @Test
    void vaciaDevuelveOptionalVacioYLimpiaHistorial() {
        var pila = new PilaDeshacer<Integer>();
        assertTrue(pila.desapilar().isEmpty());
        pila.apilar(1);
        pila.limpiar();
        assertEquals(0, pila.cantidad());
    }

    @Test
    void alSuperarCapacidadDescartaElMasAntiguo() {
        var pila = new PilaDeshacer<Integer>(3);
        pila.apilar(1);
        pila.apilar(2);
        pila.apilar(3);
        pila.apilar(4);

        assertEquals(3, pila.cantidad());
        assertEquals(4, pila.desapilar().orElseThrow());
        assertEquals(3, pila.desapilar().orElseThrow());
        assertEquals(2, pila.desapilar().orElseThrow());
        assertTrue(pila.estaVacia());
    }
}
