package com.farmacia.controller;

import com.farmacia.config.SeguridadConfiguracion;
import com.farmacia.model.ClienteResumenVista;
import com.farmacia.model.MedicamentoPosVista;
import com.farmacia.service.ClienteServicio;
import com.farmacia.service.MedicamentoServicio;
import com.farmacia.service.UsuarioDetallesServicio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PreparacionBusquedaControlador.class)
@Import({SeguridadConfiguracion.class, NavegacionCompartida.class})
class PreparacionBusquedaControladorTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MedicamentoServicio medicamentoServicio;

    @MockitoBean
    private ClienteServicio clienteServicio;

    @MockitoBean
    private UsuarioDetallesServicio usuarios;

    @Test
    @DisplayName("CA-01: GET /ventas/preparacion/medicamentos devuelve coincidencias con lote FEFO real para VENDEDOR")
    void buscarMedicamentos_vendedorDevuelveCoincidenciasConLoteFefo() throws Exception {
        var amox = new MedicamentoPosVista(
                10,
                "MED-010",
                "Amoxicilina",
                "500 mg",
                "CAPSULA",
                new BigDecimal("1.50"),
                48,
                "L-FEFO (12/2026)");
        when(medicamentoServicio.buscarParaPos("amox", 15)).thenReturn(List.of(amox));

        mvc.perform(get("/ventas/preparacion/medicamentos")
                        .param("buscar", "amox")
                        .param("limit", "15")
                        .with(user("vendedor1").roles("VENDEDOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].idMedicamento").value(10))
                .andExpect(jsonPath("$[0].codigo").value("MED-010"))
                .andExpect(jsonPath("$[0].nombre").value("Amoxicilina"))
                .andExpect(jsonPath("$[0].loteFefoSugerido").value("L-FEFO (12/2026)"));

        verify(medicamentoServicio).buscarParaPos("amox", 15);
    }

    @Test
    @DisplayName("CA-02: Solo ADMINISTRADOR y VENDEDOR acceden a /ventas/preparacion/*; COMPRAS y ALMACENERO reciben 403")
    void controlAccesoPorRol_enBusquedasPos() throws Exception {
        when(medicamentoServicio.buscarParaPos("", 15)).thenReturn(List.of());
        when(clienteServicio.listar("", 15)).thenReturn(List.of());

        mvc.perform(get("/ventas/preparacion/medicamentos")
                        .with(user("admin1").roles("ADMINISTRADOR")))
                .andExpect(status().isOk());

        mvc.perform(get("/ventas/preparacion/clientes")
                        .with(user("vendedor1").roles("VENDEDOR")))
                .andExpect(status().isOk());

        mvc.perform(get("/ventas/preparacion/medicamentos")
                        .with(user("compras1").roles("COMPRAS")))
                .andExpect(status().isForbidden());

        mvc.perform(get("/ventas/preparacion/clientes")
                        .with(user("almacen1").roles("ALMACENERO")))
                .andExpect(status().isForbidden());

        mvc.perform(get("/ventas/preparacion/medicamentos"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/login")));
    }

    @Test
    @DisplayName("CA-03: GET /ventas/preparacion/clientes aplica búsqueda y límite parametrizado")
    void buscarClientes_delegaCriterioYLimite() throws Exception {
        var cliente = new ClienteResumenVista(
                7,
                "DNI",
                "70123456",
                "María Paredes",
                "987654321",
                "maria@ejemplo.com",
                4L,
                true);
        when(clienteServicio.listar("7012", 10)).thenReturn(List.of(cliente));

        mvc.perform(get("/ventas/preparacion/clientes")
                        .param("buscar", "7012")
                        .param("limit", "10")
                        .with(user("vendedor1").roles("VENDEDOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].idCliente").value(7))
                .andExpect(jsonPath("$[0].numeroDocumento").value("70123456"))
                .andExpect(jsonPath("$[0].esFrecuente").value(true));

        verify(clienteServicio).listar("7012", 10);
    }
}
