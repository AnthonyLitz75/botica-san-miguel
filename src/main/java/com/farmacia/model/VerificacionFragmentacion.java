package com.farmacia.model;

/** Resultado de una verificación de integridad sobre los fragmentos horizontal o vertical. */
public record VerificacionFragmentacion(
        String codigo,
        String descripcion,
        long violaciones,
        boolean ok) {

    public static VerificacionFragmentacion de(String codigo, String descripcion, long violaciones) {
        return new VerificacionFragmentacion(codigo, descripcion, violaciones, violaciones == 0);
    }
}
