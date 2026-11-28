package com.farmacia.controller;

import com.farmacia.service.AlertaInventarioServicio;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NavegacionCompartidaTest {
    @Test
    void propagaErrorAlContarAlertasEnLugarDeMostrarCero() {
        var alertas = mock(AlertaInventarioServicio.class);
        when(alertas.totalAlertasActivas()).thenThrow(new IllegalStateException("Base de datos no disponible"));
        var navegacion = new NavegacionCompartida(alertas);
        var modelo = new ExtendedModelMap();

        assertThrows(IllegalStateException.class,
                () -> navegacion.configurarNavegacion(modelo, autenticacionAdministrador()));
        assertFalse(modelo.containsAttribute("totalAlertas"));
    }

    @Test
    void permiteNavegacionCuandoElServicioOpcionalNoEstaConfigurado() {
        var navegacion = new NavegacionCompartida(null);
        var modelo = new ExtendedModelMap();

        navegacion.configurarNavegacion(modelo, autenticacionAdministrador());

        assertFalse(modelo.containsAttribute("totalAlertas"));
    }

    private UsernamePasswordAuthenticationToken autenticacionAdministrador() {
        return new UsernamePasswordAuthenticationToken("admin", "",
                List.of(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR")));
    }
}
