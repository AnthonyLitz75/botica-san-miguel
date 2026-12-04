package com.farmacia.util;

import java.util.regex.Pattern;

public final class ValidadorTelefonoPeruano {

    private static final Pattern FORMATO_PERMITIDO = Pattern.compile("\\+?[0-9\\s().-]+");

    private ValidadorTelefonoPeruano() {
    }

    public static boolean tieneFormatoPermitido(String telefono) {
        if (telefono == null || telefono.isBlank()) {
            return true;
        }

        String limpio = telefono.strip();
        return FORMATO_PERMITIDO.matcher(limpio).matches()
                && (!limpio.startsWith("+") || limpio.startsWith("+51"));
    }

    public static boolean esValido(String telefono) {
        if (telefono == null || telefono.isBlank()) {
            return true;
        }
        if (!tieneFormatoPermitido(telefono)) {
            return false;
        }

        String normalizado = NormalizadorContacto.normalizarTelefono(telefono);
        return normalizado != null
                && (normalizado.length() == 8 || normalizado.length() == 9);
    }
}
