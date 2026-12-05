package com.farmacia.exception;

/**
 * Excepción lanzada al intentar eliminar un cliente que ya tiene ventas asociadas.
 */
public class ClienteConVentasException extends ReglaNegocioException {

    public ClienteConVentasException(String mensaje) {
        super(mensaje);
    }

    public ClienteConVentasException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
