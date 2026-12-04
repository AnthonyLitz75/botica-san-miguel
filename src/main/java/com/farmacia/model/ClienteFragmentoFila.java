package com.farmacia.model;

/** Fila de muestra de los fragmentos horizontales cliente_dni y cliente_ruc. */
public record ClienteFragmentoFila(
        Integer idCliente,
        String numeroDocumento,
        String nombreCompleto,
        String telefono,
        String correo) {
}
