package com.farmacia.controller;

import com.farmacia.config.SeguridadConfiguracion;
import com.farmacia.model.ClienteFragmentoFila;
import com.farmacia.model.FragmentacionVista;
import com.farmacia.model.UsuarioCredencialFila;
import com.farmacia.model.UsuarioPublicoFila;
import com.farmacia.model.VerificacionFragmentacion;
import com.farmacia.service.FragmentacionServicio;
import com.farmacia.service.UsuarioDetallesServicio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Pantalla /fragmentacion y permisos de acceso (BD II). */
@WebMvcTest(FragmentacionControlador.class)
@Import({SeguridadConfiguracion.class, NavegacionCompartida.class})
class FragmentacionControladorTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private FragmentacionServicio servicio;
    @MockitoBean private UsuarioDetallesServicio usuarios;

    @Test
    @DisplayName("ADMINISTRADOR obtiene 200 en /fragmentacion con resumen, cinco verificaciones arriba y bloques de fragmentos")
    void administradorVeFragmentacion() throws Exception {
        var vista = new FragmentacionVista(
                11L, 1L, 4L, 4L,
                List.of(new ClienteFragmentoFila(1, "12345678", "Ana Torres", "987654321", "ana@example.com")),
                List.of(new ClienteFragmentoFila(2, "20100070970", "Botica Central S.A.C.", null, null)),
                List.of(new UsuarioPublicoFila(1, "Admin Demo", "admin_demo", "ADMINISTRADOR", true,
                        LocalDateTime.of(2026, 11, 13, 10, 0))),
                List.of(new UsuarioCredencialFila(1)),
                List.of(
                        VerificacionFragmentacion.de("H1", "Disjunción de IDs entre cliente_dni y cliente_ruc", 0L),
                        VerificacionFragmentacion.de("H2", "Pertenencia al criterio (solo DNI en cliente_dni y solo RUC en cliente_ruc)", 0L),
                        VerificacionFragmentacion.de("H3", "Completitud horizontal: vista cliente = cliente_dni + cliente_ruc", 0L),
                        VerificacionFragmentacion.de("V1", "Correspondencia 1:1 entre usuario_publico y usuario_credencial", 0L),
                        VerificacionFragmentacion.de("V2", "Reconstrucción vertical: vista usuario = usuario_publico", 0L)));
        when(servicio.obtenerVista()).thenReturn(vista);

        String html = mvc.perform(get("/fragmentacion").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("fragmentacion/listado"))
                .andExpect(model().attribute("seccion", "Fragmentación"))
                .andExpect(model().attribute("puedeVerFragmentacion", true))
                .andExpect(content().string(containsString("Resumen de fragmentos y verificaciones")))
                .andExpect(content().string(containsString("5 de 5 verificaciones OK")))
                .andExpect(content().string(containsString("12 filas en total (11 + 1)")))
                .andExpect(content().string(containsString("5 reglas")))
                .andExpect(content().string(containsString("H1")))
                .andExpect(content().string(containsString("H2")))
                .andExpect(content().string(containsString("H3")))
                .andExpect(content().string(containsString("V1")))
                .andExpect(content().string(containsString("V2")))
                .andExpect(content().string(containsString("cliente_dni")))
                .andExpect(content().string(containsString("cliente_ruc")))
                .andExpect(content().string(containsString("usuario_publico")))
                .andExpect(content().string(containsString("usuario_credencial")))
                .andExpect(content().string(containsString("••••••••")))
                .andExpect(content().string(containsString("OK")))
                .andReturn().getResponse().getContentAsString();

        int posResumen = html.indexOf("Resumen de fragmentos y verificaciones");
        int posVerificaciones = html.indexOf("titulo-verificaciones");
        int posHorizontal = html.indexOf("titulo-horizontal");
        int posVertical = html.indexOf("titulo-vertical");
        assertTrue(posResumen >= 0 && posResumen < posVerificaciones,
                "El resumen debe ir antes de las verificaciones");
        assertTrue(posVerificaciones < posHorizontal && posHorizontal < posVertical,
                "Las verificaciones deben aparecer antes de las tablas de fragmentos");
    }

    @Test
    @DisplayName("Las violaciones mayores a cero muestran conteo de error y resumen actualizado")
    void violacionesMayoresACeroMuestranError() throws Exception {
        var vista = new FragmentacionVista(
                2L, 1L, 2L, 1L,
                List.of(), List.of(), List.of(), List.of(),
                List.of(
                        VerificacionFragmentacion.de("H1", "Disjunción", 0L),
                        VerificacionFragmentacion.de("H2", "Pertenencia", 0L),
                        VerificacionFragmentacion.de("H3", "Completitud", 0L),
                        VerificacionFragmentacion.de("V1", "Correspondencia", 3L),
                        VerificacionFragmentacion.de("V2", "Reconstrucción", 0L)));
        when(servicio.obtenerVista()).thenReturn(vista);

        mvc.perform(get("/fragmentacion").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("4 de 5 verificaciones OK")))
                .andExpect(content().string(containsString("3 filas en total (2 + 1)")))
                .andExpect(content().string(containsString("FALLA")))
                .andExpect(content().string(containsString("bad")));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"VENDEDOR", "ALMACENERO", "COMPRAS"})
    @DisplayName("Los roles distintos de ADMINISTRADOR reciben 403 en /fragmentacion")
    void otrosRolesReciben403(String rol) throws Exception {
        mvc.perform(get("/fragmentacion").with(user("u").roles(rol)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);
    }

    @Test
    @DisplayName("Usuario anónimo es redirigido al login en /fragmentacion")
    void anonimoRedirigeALogin() throws Exception {
        mvc.perform(get("/fragmentacion"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/login")));
        verifyNoInteractions(servicio);
    }
}
