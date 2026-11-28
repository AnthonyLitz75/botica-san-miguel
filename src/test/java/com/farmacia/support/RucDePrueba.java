package com.farmacia.support;

import com.farmacia.util.ValidadorRucPeruano;
import java.util.concurrent.atomic.AtomicLong;

public final class RucDePrueba {

    private static final AtomicLong SECUENCIA = new AtomicLong(10_000_000L);
    private static final int[] PESOS = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};

    private RucDePrueba() {}

    public static String generar() {
        String base = "20" + String.format("%08d", SECUENCIA.getAndIncrement());
        int suma = 0;
        for (int indice = 0; indice < PESOS.length; indice++) {
            suma += Character.digit(base.charAt(indice), 10) * PESOS[indice];
        }
        String ruc = base + (11 - suma % 11) % 10;
        if (!ValidadorRucPeruano.esValido(ruc)) {
            throw new IllegalStateException("El generador produjo un RUC de prueba inválido");
        }
        return ruc;
    }
}
