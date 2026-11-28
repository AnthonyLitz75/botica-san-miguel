package com.farmacia.exception;

public class ValidacionClienteException extends IllegalArgumentException {

    private final String campo;

    public ValidacionClienteException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
