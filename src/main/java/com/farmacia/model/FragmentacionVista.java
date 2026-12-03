package com.farmacia.model;

import java.util.List;

/** Modelo completo para la pantalla administrativa de demostración de fragmentación. */
public record FragmentacionVista(
        long totalClienteDni,
        long totalClienteRuc,
        long totalUsuarioPublico,
        long totalUsuarioCredencial,
        List<ClienteFragmentoFila> clientesDni,
        List<ClienteFragmentoFila> clientesRuc,
        List<UsuarioPublicoFila> usuariosPublicos,
        List<UsuarioCredencialFila> usuariosCredenciales,
        List<VerificacionFragmentacion> verificaciones) {

    public boolean todasVerificacionesOk() {
        return verificaciones != null && verificaciones.stream().allMatch(VerificacionFragmentacion::ok);
    }

    public long totalClientesVista() {
        return totalClienteDni + totalClienteRuc;
    }

    public long verificacionesOk() {
        return verificaciones == null ? 0L : verificaciones.stream().filter(VerificacionFragmentacion::ok).count();
    }

    public int totalVerificaciones() {
        return verificaciones == null ? 0 : verificaciones.size();
    }
}
