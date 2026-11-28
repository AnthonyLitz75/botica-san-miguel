package com.farmacia.exception;

public class ValidacionProveedorException extends RuntimeException {

    private final String campo;

    public ValidacionProveedorException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
