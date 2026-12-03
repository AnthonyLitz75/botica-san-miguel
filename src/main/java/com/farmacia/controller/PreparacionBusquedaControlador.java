package com.farmacia.controller;

import com.farmacia.model.ClienteResumenVista;
import com.farmacia.service.ClienteServicio;
import com.farmacia.service.MedicamentoServicio;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de búsqueda acotada para los autocompletados de sesión en Caja POS.
 */
@RestController
@RequestMapping("/ventas/preparacion")
public class PreparacionBusquedaControlador {

    private final MedicamentoServicio medicamentoServicio;
    private final ClienteServicio clienteServicio;

    public PreparacionBusquedaControlador(
            MedicamentoServicio medicamentoServicio,
            ClienteServicio clienteServicio) {
        this.medicamentoServicio = medicamentoServicio;
        this.clienteServicio = clienteServicio;
    }

    @GetMapping("/medicamentos")
    public List<?> buscarMedicamentos(
            @RequestParam(name = "buscar", defaultValue = "") String buscar,
            @RequestParam(name = "limit", defaultValue = "15") int limit) {
        return medicamentoServicio.buscarParaPos(buscar, limit);
    }

    @GetMapping("/clientes")
    public List<ClienteResumenVista> buscarClientes(
            @RequestParam(name = "buscar", defaultValue = "") String buscar,
            @RequestParam(name = "limit", defaultValue = "15") int limit) {
        return clienteServicio.listar(buscar, limit);
    }
}
