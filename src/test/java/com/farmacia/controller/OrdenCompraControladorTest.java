package com.farmacia.controller;

import com.farmacia.config.SeguridadConfiguracion;
import com.farmacia.dto.OrdenCompraFormulario;
import com.farmacia.model.OrdenCompraListadoVista;
import com.farmacia.service.MedicamentoServicio;
import com.farmacia.service.OrdenCompraServicio;
import com.farmacia.service.ProveedorServicio;
import com.farmacia.service.UsuarioDetallesServicio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Pruebas del controlador de órdenes de compra para spec 018 (CA-3.1, CA-3.2).
 */
@WebMvcTest(OrdenCompraControlador.class)
@Import({SeguridadConfiguracion.class, NavegacionCompartida.class})
class OrdenCompraControladorTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private OrdenCompraServicio servicio;

    @MockitoBean
    private ProveedorServicio proveedorServicio;

    @MockitoBean
    private MedicamentoServicio medicamentoServicio;

    @MockitoBean
    private UsuarioDetallesServicio usuarios;

    @Test
    @DisplayName("CA-3.2: ?estado=PENDIENTE filtra por estado en el servicio y pasa estadoSeleccionado y paginacion al modelo")
    void filtrarPorEstadoPendiente() throws Exception {
        var orden = new OrdenCompraListadoVista(1, "OC-2026-0001", 1, 10, "Droguería Farmaperú",
                LocalDateTime.now(), "PENDIENTE", new BigDecimal("100.00"), null);

        when(servicio.listarVista("PENDIENTE", 1)).thenReturn(new OrdenCompraServicio.OrdenesPaginadas(List.of(orden), 1, 1, 1));
        when(servicio.contarPorEstado()).thenReturn(Map.of(
                "TODAS", 4,
                "PENDIENTE", 1,
                "PARCIALMENTE_RECIBIDA", 1,
                "RECIBIDA", 1,
                "CANCELADA", 1));

        mvc.perform(get("/ordenes-compra")
                        .param("estado", "PENDIENTE")
                        .with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("ordenes-compra/listado"))
                .andExpect(model().attribute("estadoSeleccionado", "PENDIENTE"))
                .andExpect(model().attributeExists("conteosPorEstado"))
                .andExpect(model().attributeExists("paginacion"))
                .andExpect(model().attribute("ordenes", List.of(orden)));

        verify(servicio).listarVista("PENDIENTE", 1);
    }

    @Test
    @DisplayName("CA-3.1: listar sin estado consulta todas las ordenes y entrega conteos por estado")
    void listarSinEstadoConsultaTodas() throws Exception {
        when(servicio.listarVista(null, 1)).thenReturn(new OrdenCompraServicio.OrdenesPaginadas(List.of(), 0, 1, 1));
        when(servicio.contarPorEstado()).thenReturn(Map.of(
                "TODAS", 0,
                "PENDIENTE", 0,
                "PARCIALMENTE_RECIBIDA", 0,
                "RECIBIDA", 0,
                "CANCELADA", 0));

        mvc.perform(get("/ordenes-compra")
                        .with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("ordenes-compra/listado"))
                .andExpect(model().attributeExists("conteosPorEstado"))
                .andExpect(model().attributeExists("paginacion"));

        verify(servicio).listarVista(null, 1);
    }

    @Test
    @DisplayName("CA-3.1: listar con estado en blanco normaliza a null y consulta todas las ordenes")
    void listarConEstadoEnBlancoNormalizaANull() throws Exception {
        when(servicio.listarVista(null, 1)).thenReturn(new OrdenCompraServicio.OrdenesPaginadas(List.of(), 0, 1, 1));
        when(servicio.contarPorEstado()).thenReturn(Map.of(
                "TODAS", 0,
                "PENDIENTE", 0,
                "PARCIALMENTE_RECIBIDA", 0,
                "RECIBIDA", 0,
                "CANCELADA", 0));

        mvc.perform(get("/ordenes-compra")
                        .param("estado", "   ")
                        .with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("ordenes-compra/listado"))
                .andExpect(model().attributeExists("paginacion"));

        verify(servicio).listarVista(null, 1);
    }

    @Test
    @DisplayName("Paginación: ?pagina=2 consulta página 2 con filtro de estado preservado")
    void listarConPaginacion() throws Exception {
        when(servicio.listarVista("PENDIENTE", 2)).thenReturn(new OrdenCompraServicio.OrdenesPaginadas(List.of(), 30, 2, 2));
        when(servicio.contarPorEstado()).thenReturn(Map.of("TODAS", 30, "PENDIENTE", 30));

        mvc.perform(get("/ordenes-compra")
                        .param("estado", "PENDIENTE")
                        .param("pagina", "2")
                        .with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("pagina", 2))
                .andExpect(model().attribute("paginas", 2))
                .andExpect(model().attribute("total", 30))
                .andExpect(model().attributeExists("paginacion"));

        verify(servicio).listarVista("PENDIENTE", 2);
    }

    @Test
    @DisplayName("CA-04: GET /ordenes-compra/nuevo incluye plantilla y botón para múltiples ítems")
    void nuevoFormulario_incluyeControlesMultiItem() throws Exception {
        when(proveedorServicio.listarActivos()).thenReturn(List.of());
        when(medicamentoServicio.listarActivos()).thenReturn(List.of());

        mvc.perform(get("/ordenes-compra/nuevo")
                        .with(user("compras1").roles("COMPRAS")))
                .andExpect(status().isOk())
                .andExpect(view().name("ordenes-compra/formulario"))
                .andExpect(content().string(containsString("id=\"btn-agregar-fila-orden\"")))
                .andExpect(content().string(containsString("id=\"plantilla-fila-orden\"")))
                .andExpect(content().string(containsString("name=\"detalles[0].idMedicamento\"")));
    }

    @Test
    @DisplayName("CA-04 / CA-05: POST /ordenes-compra enlaza múltiples detalles indexados secuencialmente")
    void guardarOrden_enlazaMultiplesDetallesIndexados() throws Exception {
        var captor = ArgumentCaptor.forClass(OrdenCompraFormulario.class);
        when(servicio.guardar(eq("compras1"), captor.capture())).thenReturn(42);

        mvc.perform(post("/ordenes-compra")
                        .with(csrf())
                        .with(user("compras1").roles("COMPRAS"))
                        .param("idProveedor", "3")
                        .param("observaciones", "Reposicion mensual de antibioticos y analgesicos para mostrador")
                        .param("detalles[0].idMedicamento", "10")
                        .param("detalles[0].cantidadSolicitada", "50")
                        .param("detalles[0].costoUnitario", "1.20")
                        .param("detalles[1].idMedicamento", "20")
                        .param("detalles[1].cantidadSolicitada", "30")
                        .param("detalles[1].costoUnitario", "2.50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ordenes-compra/42"));

        OrdenCompraFormulario enviado = captor.getValue();
        assertEquals(3, enviado.idProveedor());
        assertEquals(2, enviado.detalles().size());
        assertEquals(10, enviado.detalles().get(0).idMedicamento());
        assertEquals(50, enviado.detalles().get(0).cantidadSolicitada());
        assertEquals(new BigDecimal("1.20"), enviado.detalles().get(0).costoUnitario());
        assertEquals(20, enviado.detalles().get(1).idMedicamento());
        assertEquals(30, enviado.detalles().get(1).cantidadSolicitada());
        assertEquals(new BigDecimal("2.50"), enviado.detalles().get(1).costoUnitario());
    }
}
