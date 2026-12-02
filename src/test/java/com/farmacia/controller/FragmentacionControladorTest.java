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
    @DisplayName("ADMINISTRADOR obtiene 200 en /fragmentacion con los bloques horizontal, vertical y verificaciones")
    void administradorVeFragmentacion() throws Exception {
        var vista = new FragmentacionVista(
                1L, 1L, 1L, 1L,
                List.of(new ClienteFragmentoFila(1, "12345678", "Ana Torres", "987654321", "ana@example.com")),
                List.of(new ClienteFragmentoFila(2, "20100070970", "Botica Central S.A.C.", null, null)),
                List.of(new UsuarioPublicoFila(1, "Admin Demo", "admin_demo", "ADMINISTRADOR", true,
                        LocalDateTime.of(2026, 11, 13, 10, 0))),
                List.of(new UsuarioCredencialFila(1)),
                List.of(
                        VerificacionFragmentacion.de("H1", "Disjunción de IDs entre cliente_dni y cliente_ruc", 0L),
                        VerificacionFragmentacion.de("V1", "Correspondencia 1:1 entre usuario_publico y usuario_credencial", 0L)));
        when(servicio.obtenerVista()).thenReturn(vista);

        mvc.perform(get("/fragmentacion").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("fragmentacion/listado"))
                .andExpect(model().attribute("seccion", "Fragmentación"))
                .andExpect(model().attribute("puedeVerFragmentacion", true))
                .andExpect(content().string(containsString("cliente_dni")))
                .andExpect(content().string(containsString("cliente_ruc")))
                .andExpect(content().string(containsString("usuario_publico")))
                .andExpect(content().string(containsString("usuario_credencial")))
                .andExpect(content().string(containsString("••••••••")))
                .andExpect(content().string(containsString("OK")));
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
