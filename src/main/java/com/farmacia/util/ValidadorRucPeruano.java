package com.farmacia.util;

public final class ValidadorRucPeruano {

    private static final int[] PESOS = { 5, 4, 3, 2, 7, 6, 5, 4, 3, 2 };

    private ValidadorRucPeruano() {
    }

    public static boolean esValido(String ruc) {
        if (ruc == null || !ruc.matches("(10|15|17|20)[0-9]{9}")) {
            return false;
        }

        int suma = 0;
        for (int indice = 0; indice < PESOS.length; indice++) {
            suma += Character.digit(ruc.charAt(indice), 10) * PESOS[indice];
        }

        int digitoVerificador = (11 - suma % 11) % 10;
        return digitoVerificador == Character.digit(ruc.charAt(10), 10);
    }
}
