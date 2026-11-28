package com.farmacia.exception;

public class ValidacionCategoriaException extends IllegalArgumentException {

    private final String campo;

    public ValidacionCategoriaException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
