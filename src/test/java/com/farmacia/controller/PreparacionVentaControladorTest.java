package com.farmacia.controller;

import com.farmacia.dto.PreparacionVentaCambioFormulario;
import com.farmacia.model.PreparacionVentaVista;
import com.farmacia.service.PreparacionVentaServicio;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PreparacionVentaControladorTest {
    @Test
    void delegaLasOperacionesConElUsuarioAutenticado() {
        var servicio = mock(PreparacionVentaServicio.class);
        var controlador = new PreparacionVentaControlador(servicio);
        var auth = UsernamePasswordAuthenticationToken.authenticated("vendedor", null, List.of());
        var vista = new PreparacionVentaVista(List.of(), BigDecimal.ZERO.setScale(2), false);
        when(servicio.obtener("vendedor")).thenReturn(vista);
        when(servicio.agregar(eq("vendedor"), any())).thenReturn(vista);
        when(servicio.retirar("vendedor", 8)).thenReturn(vista);
        when(servicio.deshacer("vendedor")).thenReturn(vista);

        assertSame(vista, controlador.obtener(auth));
        assertSame(vista, controlador.agregar(auth, new PreparacionVentaCambioFormulario(4, 1)));
        assertSame(vista, controlador.agregarForm(auth, new PreparacionVentaCambioFormulario(4, 1)));
        assertSame(vista, controlador.retirar(auth, 8));
        assertSame(vista, controlador.deshacer(auth));
        verify(servicio, times(2)).agregar(eq("vendedor"), any());
        verify(servicio).retirar("vendedor", 8);
        verify(servicio).deshacer("vendedor");
    }

    @Test
    void delegaElDescuentoDeUnaLinea() {
        var servicio = mock(PreparacionVentaServicio.class);
        var auth = UsernamePasswordAuthenticationToken.authenticated("vendedor", null, List.of());
        var vista = new PreparacionVentaVista(List.of(), BigDecimal.ZERO.setScale(2), false);
        when(servicio.aplicarDescuento("vendedor", 8, new BigDecimal("5.00"))).thenReturn(vista);

        assertSame(vista, new PreparacionVentaControlador(servicio).aplicarDescuento(auth, 8,
                new com.farmacia.dto.DescuentoLineaFormulario(new BigDecimal("5.00"))));
    }

    @Test
    void delegaLaModificacionDeCantidadDeUnaLinea() {
        var servicio = mock(PreparacionVentaServicio.class);
        var auth = UsernamePasswordAuthenticationToken.authenticated("vendedor", null, List.of());
        var vista = new PreparacionVentaVista(List.of(), BigDecimal.ZERO.setScale(2), false);
        when(servicio.modificarCantidad("vendedor", 8, 3)).thenReturn(vista);

        assertSame(vista, new PreparacionVentaControlador(servicio).modificarCantidad(auth, 8,
                new com.farmacia.dto.CantidadLineaFormulario(3)));
        verify(servicio).modificarCantidad("vendedor", 8, 3);
    }

    @Test
    void delegaLaLimpiezaDeLaPreparacion() {
        var servicio = mock(PreparacionVentaServicio.class);
        var controlador = new PreparacionVentaControlador(servicio);
        var auth = UsernamePasswordAuthenticationToken.authenticated("vendedor", null, List.of());
        var vista = new PreparacionVentaVista(List.of(), BigDecimal.ZERO.setScale(2), false);
        when(servicio.obtener("vendedor")).thenReturn(vista);

        assertSame(vista, controlador.limpiar(auth));
        verify(servicio).limpiar("vendedor");
    }

    @Test
    void traduceErroresDeReglaDeNegocioARespuesta400() throws Exception {
        var servicio = mock(PreparacionVentaServicio.class);
        var auth = UsernamePasswordAuthenticationToken.authenticated("vendedor", null, List.of());
        when(servicio.agregar(eq("vendedor"), any()))
                .thenThrow(new IllegalArgumentException("Stock insuficiente"));

        var mvc = MockMvcBuilders.standaloneSetup(new PreparacionVentaControlador(servicio))
                .setControllerAdvice(new GlobalRestExceptionHandler())
                .build();

        mvc.perform(post("/ventas/preparacion")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idMedicamento\":4,\"cantidad\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Stock insuficiente"));
    }
}
