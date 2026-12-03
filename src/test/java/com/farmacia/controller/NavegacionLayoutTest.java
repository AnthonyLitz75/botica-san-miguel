package com.farmacia.controller;

import com.farmacia.config.SeguridadConfiguracion;
import com.farmacia.service.AlertaInventarioServicio;
import com.farmacia.service.ClienteServicio;
import com.farmacia.service.UsuarioDetallesServicio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifica que el layout lateral incluya el botón accesible de colapso sin alterar opciones por rol. */
@WebMvcTest(ClienteWebControlador.class)
@Import({SeguridadConfiguracion.class, NavegacionCompartida.class})
class NavegacionLayoutTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private ClienteServicio clienteServicio;
    @MockitoBean private AlertaInventarioServicio alertaInventarioServicio;
    @MockitoBean private UsuarioDetallesServicio usuarios;

    @Test
    @DisplayName("El layout incluye botón de alternar sidebar con atributos ARIA y scripts de persistencia")
    void layoutIncluyeBotonAlternarSidebarYScripts() throws Exception {
        when(clienteServicio.listar("")).thenReturn(List.of());
        when(alertaInventarioServicio.totalAlertasActivas()).thenReturn(3);

        mvc.perform(get("/clientes").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"btn-alternar-sidebar\"")))
                .andExpect(content().string(containsString("aria-label=\"Contraer menú\"")))
                .andExpect(content().string(containsString("aria-expanded=\"true\"")))
                .andExpect(content().string(containsString("aria-controls=\"sidebar-lateral\"")))
                .andExpect(content().string(containsString("/js/modulos/sidebar-estado.js")))
                .andExpect(content().string(containsString("/js/modulos/sidebar-colapso.js")))
                .andExpect(content().string(containsString("class=\"bd\">3</span>")))
                .andExpect(content().string(containsString("/fragmentacion")))
                .andExpect(content().string(containsString("/usuarios")));
    }

    @Test
    @DisplayName("El rol VENDEDOR conserva sus opciones visibles y no recibe rutas administrativas")
    void vendedorConservaOpcionesDeSuRol() throws Exception {
        when(clienteServicio.listar("")).thenReturn(List.of());
        when(alertaInventarioServicio.totalAlertasActivas()).thenReturn(0);

        mvc.perform(get("/clientes").with(user("vendedor").roles("VENDEDOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"btn-alternar-sidebar\"")))
                .andExpect(content().string(containsString("/ventas/mias")))
                .andExpect(content().string(not(containsString("/fragmentacion"))))
                .andExpect(content().string(not(containsString("/usuarios"))));
    }
}
