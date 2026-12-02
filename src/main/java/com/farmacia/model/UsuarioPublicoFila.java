package com.farmacia.model;

import com.farmacia.util.FormatoUltimoAcceso;
import java.time.LocalDateTime;

/** Fila de muestra del fragmento vertical usuario_publico (sin credenciales). */
public record UsuarioPublicoFila(
        Integer idUsuario,
        String nombre,
        String nombreUsuario,
        String rol,
        boolean activo,
        LocalDateTime ultimoAcceso) {

    public String ultimoAccesoTexto() {
        return FormatoUltimoAcceso.formatear(ultimoAcceso);
    }

    public String ultimoAccesoTitulo() {
        return FormatoUltimoAcceso.formatearCompleto(ultimoAcceso);
    }
}
