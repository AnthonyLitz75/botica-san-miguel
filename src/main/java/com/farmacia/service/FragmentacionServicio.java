package com.farmacia.service;

import com.farmacia.model.FragmentacionVista;
import com.farmacia.model.VerificacionFragmentacion;
import com.farmacia.repository.FragmentacionRepositorio;
import java.util.List;
import org.springframework.stereotype.Service;

/** Servicio delgado que arma la vista de inspección de fragmentación horizontal y vertical. */
@Service
public class FragmentacionServicio {

    private final FragmentacionRepositorio repositorio;

    public FragmentacionServicio(FragmentacionRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    public FragmentacionVista obtenerVista() {
        long totalClienteDni = repositorio.contarClientesDni();
        long totalClienteRuc = repositorio.contarClientesRuc();
        long totalUsuarioPublico = repositorio.contarUsuariosPublicos();
        long totalUsuarioCredencial = repositorio.contarUsuariosCredenciales();

        var clientesDni = repositorio.listarMuestraClientesDni();
        var clientesRuc = repositorio.listarMuestraClientesRuc();
        var usuariosPublicos = repositorio.listarMuestraUsuariosPublicos();
        var usuariosCredenciales = repositorio.listarMuestraUsuariosCredenciales();

        List<VerificacionFragmentacion> verificaciones = List.of(
                VerificacionFragmentacion.de("H1",
                        "Disjunción de IDs entre cliente_dni y cliente_ruc",
                        repositorio.verificarH1IdsRepetidosCliente()),
                VerificacionFragmentacion.de("H2",
                        "Pertenencia al criterio (solo DNI en cliente_dni y solo RUC en cliente_ruc)",
                        repositorio.verificarH2FilasFueraDeCriterioCliente()),
                VerificacionFragmentacion.de("H3",
                        "Completitud horizontal: vista cliente = cliente_dni + cliente_ruc",
                        repositorio.verificarH3CompletitudHorizontalCliente()),
                VerificacionFragmentacion.de("V1",
                        "Correspondencia 1:1 entre usuario_publico y usuario_credencial",
                        repositorio.verificarV1HuerfanosUsuario()),
                VerificacionFragmentacion.de("V2",
                        "Reconstrucción vertical: vista usuario = usuario_publico",
                        repositorio.verificarV2ReconstruccionVerticalUsuario()));

        return new FragmentacionVista(
                totalClienteDni,
                totalClienteRuc,
                totalUsuarioPublico,
                totalUsuarioCredencial,
                clientesDni,
                clientesRuc,
                usuariosPublicos,
                usuariosCredenciales,
                verificaciones);
    }
}
