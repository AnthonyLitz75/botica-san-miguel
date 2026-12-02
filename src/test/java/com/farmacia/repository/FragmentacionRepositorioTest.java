package com.farmacia.repository;

import com.farmacia.service.FragmentacionServicio;
import com.farmacia.support.RucDePrueba;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pruebas de integración con Testcontainers sobre los fragmentos físicos de V12. */
@AutoConfigureMockMvc
class FragmentacionRepositorioTest extends AbstractRepositorioIntegrationTest {

    private static final String HASH_CONOCIDO = "{bcrypt}$2a$10$HASH_SECRETO_PRUEBA_BD2_NO_EXPONER";

    @Autowired private FragmentacionRepositorio repositorio;
    @Autowired private FragmentacionServicio servicio;
    @Autowired private MockMvc mvc;

    @BeforeEach
    void limpiar() {
        limpiarBaseDeDatos();
    }

    @Test
    @DisplayName("Conteos y las 5 verificaciones son correctos tras insertar clientes DNI/RUC y usuario vía vistas, sin exponer clave_hash")
    void conteosVerificacionesYProteccionDeHash() throws Exception {
        String ruc = RucDePrueba.generar();
        jdbcTemplate.update("""
                INSERT INTO cliente (tipo_documento, numero_documento, nombre_completo, telefono, correo)
                VALUES ('DNI', '44556677', 'María López', '987654321', 'maria@example.com'),
                       ('RUC', ?, 'Farmacia Proveedora S.A.C.', '912345678', 'contacto@farmacia.pe')
                """, ruc);

        jdbcTemplate.update("""
                INSERT INTO usuario (nombre, nombre_usuario, clave_hash, rol, activo)
                VALUES ('Admin Prueba', 'admin_frag', ?, 'ADMINISTRADOR', true)
                """, HASH_CONOCIDO);

        assertEquals(1L, repositorio.contarClientesDni());
        assertEquals(1L, repositorio.contarClientesRuc());
        assertEquals(1L, repositorio.contarUsuariosPublicos());
        assertEquals(1L, repositorio.contarUsuariosCredenciales());

        assertEquals(1, repositorio.listarMuestraClientesDni().size());
        assertEquals("44556677", repositorio.listarMuestraClientesDni().getFirst().numeroDocumento());
        assertEquals(1, repositorio.listarMuestraClientesRuc().size());
        assertEquals(ruc, repositorio.listarMuestraClientesRuc().getFirst().numeroDocumento());

        var usuariosPublicos = repositorio.listarMuestraUsuariosPublicos();
        var usuariosCredenciales = repositorio.listarMuestraUsuariosCredenciales();
        assertEquals(1, usuariosPublicos.size());
        assertEquals("admin_frag", usuariosPublicos.getFirst().nombreUsuario());
        assertEquals(1, usuariosCredenciales.size());
        assertEquals(usuariosPublicos.getFirst().idUsuario(), usuariosCredenciales.getFirst().idUsuario());

        assertEquals(0L, repositorio.verificarH1IdsRepetidosCliente());
        assertEquals(0L, repositorio.verificarH2FilasFueraDeCriterioCliente());
        assertEquals(0L, repositorio.verificarH3CompletitudHorizontalCliente());
        assertEquals(0L, repositorio.verificarV1HuerfanosUsuario());
        assertEquals(0L, repositorio.verificarV2ReconstruccionVerticalUsuario());

        var vista = servicio.obtenerVista();
        assertEquals(5, vista.verificaciones().size());
        assertTrue(vista.todasVerificacionesOk());

        assertFalse(usuariosPublicos.toString().contains(HASH_CONOCIDO));
        assertFalse(usuariosCredenciales.toString().contains(HASH_CONOCIDO));
        assertFalse(vista.toString().contains(HASH_CONOCIDO));

        mvc.perform(get("/fragmentacion").with(user("admin_frag").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(HASH_CONOCIDO))))
                .andExpect(content().string(containsString("••••••••")))
                .andExpect(content().string(containsString("44556677")))
                .andExpect(content().string(containsString(ruc)));
    }
}
