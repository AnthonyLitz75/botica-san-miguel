package com.farmacia.service;

import com.farmacia.repository.AbstractRepositorioIntegrationTest;
import com.farmacia.repository.ClienteRepositorio;
import com.farmacia.support.RucDePrueba;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.farmacia.dto.ClienteFormulario;
import com.farmacia.exception.ClienteConVentasException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ClienteServicioPersistenciaTest extends AbstractRepositorioIntegrationTest {
    @Autowired private ClienteServicio servicio;

    @Test
    void creaBuscaActualizaYRechazaDocumentoDuplicado() {
        Integer id = servicio.guardar(formulario(" DNI ", "12345678", " Ana Pérez "));

        assertEquals("Ana Pérez", servicio.buscarPorId(id).orElseThrow().nombreCompleto());
        assertEquals(id, servicio.buscarPorDocumento("DNI", "12345678").orElseThrow().idCliente());
        assertTrue(servicio.listar("12345678").stream().anyMatch(cliente -> cliente.idCliente().equals(id)));

        assertTrue(servicio.actualizar(id, formulario("DNI", "12345678", "Ana María Pérez")));
        assertEquals("Ana María Pérez", servicio.buscarPorId(id).orElseThrow().nombreCompleto());
        assertThrows(DuplicateKeyException.class,
                () -> servicio.guardar(formulario("DNI", "12345678", "Otra Persona")));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.guardar(formulario("DNI", "20123456789", "RUC con tipo DNI")));
        assertFalse(servicio.actualizar(Integer.MAX_VALUE,
                formulario("DNI", "12345678", "No existe")));
    }

    @Test
    void listarTraeComprasCorrectasParaClientesYRespetaFiltroTexto() {
        int idUsuario = jdbcTemplate.queryForObject("""
                INSERT INTO usuario(nombre, nombre_usuario, clave_hash, rol)
                VALUES ('Cajero Test T1901', 'cajero_t1901', 'x', 'VENDEDOR') RETURNING id_usuario
                """, Integer.class);

        Integer idCli0 = servicio.guardar(formulario("DNI", "11112222", "Carlos Sin Compras"));
        Integer idCli1 = servicio.guardar(formulario("DNI", "33334444", "Beto Una Compra"));
        Integer idCli12 = servicio.guardar(formulario("DNI", "55556666", "Ana Doce Compras"));

        // 1 venta para Beto
        jdbcTemplate.update("""
                INSERT INTO venta(id_usuario, id_cliente, subtotal, total, numero_comprobante)
                VALUES (?, ?, 10.00, 10.00, 'B001-90000001')
                """, idUsuario, idCli1);

        // 12 ventas para Ana
        for (int i = 1; i <= 12; i++) {
            jdbcTemplate.update("""
                    INSERT INTO venta(id_usuario, id_cliente, subtotal, total, numero_comprobante)
                    VALUES (?, ?, 10.00, 10.00, ?)
                    """, idUsuario, idCli12, String.format("B001-91%06d", i));
        }

        var listado = servicio.listar("");
        var c0 = listado.stream().filter(c -> c.idCliente().equals(idCli0)).findFirst().orElseThrow();
        assertEquals(0L, c0.compras(), "Cliente sin compras debe tener 0");

        var c1 = listado.stream().filter(c -> c.idCliente().equals(idCli1)).findFirst().orElseThrow();
        assertEquals(1L, c1.compras(), "Cliente con 1 venta debe tener 1 compra");

        var c12 = listado.stream().filter(c -> c.idCliente().equals(idCli12)).findFirst().orElseThrow();
        assertEquals(12L, c12.compras(), "Cliente con 12 ventas debe tener 12 compras");

        // Filtro por texto conserva el conteo de compras
        var filtroNombre = servicio.listar("Doce");
        assertEquals(1, filtroNombre.size());
        assertEquals(idCli12, filtroNombre.get(0).idCliente());
        assertEquals(12L, filtroNombre.get(0).compras());

        var filtroDoc = servicio.listar("33334444");
        assertEquals(1, filtroDoc.size());
        assertEquals(idCli1, filtroDoc.get(0).idCliente());
        assertEquals(1L, filtroDoc.get(0).compras());
    }

    @Test
    void rechazaTelefonoYCorreoDuplicadosConBaseReal() {
        Integer id1 = servicio.guardar(new ClienteFormulario(
                "DNI", "44556677", "Cliente Original", "987000111", "original@test.com"));

        // Mismo teléfono -> lanza ValidacionContactoException
        var exTel = assertThrows(com.farmacia.exception.ValidacionContactoException.class, () ->
                servicio.guardar(new ClienteFormulario("DNI", "44556678", "Cliente 2", " 987000111 ", "otro@test.com")));
        assertTrue(exTel.tieneError("telefono"));
        assertEquals("Este teléfono ya está registrado a nombre de Cliente Original.", exTel.getError("telefono"));

        // Mismo correo con distinta capitalización -> lanza ValidacionContactoException
        var exCor = assertThrows(com.farmacia.exception.ValidacionContactoException.class, () ->
                servicio.guardar(new ClienteFormulario("DNI", "44556679", "Cliente 3", "987000222", " Original@Test.Com ")));
        assertTrue(exCor.tieneError("correo"));
        assertEquals("Este correo ya está registrado a nombre de Cliente Original.", exCor.getError("correo"));

        // Editar propio registro con mismos datos es permitido
        assertTrue(servicio.actualizar(id1, new ClienteFormulario(
                "DNI", "44556677", "Cliente Original Actualizado", "987000111", "original@test.com")));
    }

    @Test
    @DisplayName("(a) Elimina físicamente un cliente DNI sin ventas y registra auditoría")
    void eliminaClienteDniSinVentas() {
        Integer id = servicio.guardar(formulario("DNI", "71234561", "Cliente Dni Borrable"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cliente_dni WHERE id_cliente = ?", Integer.class, id));

        assertTrue(servicio.eliminar(id));

        assertTrue(servicio.buscarPorId(id).isEmpty());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cliente_dni WHERE id_cliente = ?", Integer.class, id));
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auditoria
                WHERE accion = 'ELIMINAR' AND entidad = 'CLIENTE' AND id_entidad = ?
                """, Integer.class, String.valueOf(id)));
    }

    @Test
    @DisplayName("(b) Elimina físicamente un cliente RUC sin ventas y registra auditoría")
    void eliminaClienteRucSinVentas() {
        String ruc = RucDePrueba.generar();
        Integer id = servicio.guardar(formulario("RUC", ruc, "Botica Borrable SAC"));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cliente_ruc WHERE id_cliente = ?", Integer.class, id));

        assertTrue(servicio.eliminar(id));

        assertTrue(servicio.buscarPorId(id).isEmpty());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cliente_ruc WHERE id_cliente = ?", Integer.class, id));
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auditoria
                WHERE accion = 'ELIMINAR' AND entidad = 'CLIENTE' AND id_entidad = ?
                """, Integer.class, String.valueOf(id)));
    }

    @Test
    @DisplayName("(c) Rechaza eliminar cliente con ventas y conserva el registro en su fragmento")
    void rechazaEliminarClienteConVentasYLoConservaEnSuFragmento() {
        int idUsuario = jdbcTemplate.queryForObject("""
                INSERT INTO usuario(nombre, nombre_usuario, clave_hash, rol)
                VALUES ('Vendedor Borrado', 'vend_borrado_c', 'x', 'VENDEDOR') RETURNING id_usuario
                """, Integer.class);

        Integer idDni = servicio.guardar(formulario("DNI", "72345678", "Cliente Con Venta DNI"));
        Integer idRuc = servicio.guardar(formulario("RUC", RucDePrueba.generar(), "Empresa Con Venta RUC"));

        jdbcTemplate.update("""
                INSERT INTO venta(id_usuario, id_cliente, subtotal, total, numero_comprobante)
                VALUES (?, ?, 15.00, 15.00, 'B001-92000001'),
                       (?, ?, 25.00, 25.00, 'B001-92000002')
                """, idUsuario, idDni, idUsuario, idRuc);

        var exDni = assertThrows(ClienteConVentasException.class, () -> servicio.eliminar(idDni));
        assertEquals(ClienteRepositorio.MENSAJE_CLIENTE_CON_VENTAS, exDni.getMessage());

        var exRuc = assertThrows(ClienteConVentasException.class, () -> servicio.eliminar(idRuc));
        assertEquals(ClienteRepositorio.MENSAJE_CLIENTE_CON_VENTAS, exRuc.getMessage());

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cliente_dni WHERE id_cliente = ?", Integer.class, idDni));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cliente_ruc WHERE id_cliente = ?", Integer.class, idRuc));
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auditoria
                WHERE accion = 'ELIMINAR' AND entidad = 'CLIENTE' AND id_entidad IN (?, ?)
                """, Integer.class, String.valueOf(idDni), String.valueOf(idRuc)));
    }

    @Test
    @DisplayName("(d) Trigger fn_cliente_vista bloquea DELETE SQL directo sobre vista cliente si tiene ventas (P0001)")
    void triggerBloqueaDeleteSqlDirectoSobreVistaClienteConVentas() {
        int idUsuario = jdbcTemplate.queryForObject("""
                INSERT INTO usuario(nombre, nombre_usuario, clave_hash, rol)
                VALUES ('Vendedor Trigger', 'vend_trigger_d', 'x', 'VENDEDOR') RETURNING id_usuario
                """, Integer.class);
        Integer idCliente = servicio.guardar(formulario("DNI", "73456789", "Cliente Protegido Trigger"));
        jdbcTemplate.update("""
                INSERT INTO venta(id_usuario, id_cliente, subtotal, total, numero_comprobante)
                VALUES (?, ?, 20.00, 20.00, 'B001-92000003')
                """, idUsuario, idCliente);

        SQLException sqlEx = jdbcTemplate.execute((Connection conexion) -> {
            Savepoint punto = conexion.setSavepoint("antes_delete_cliente");
            try (PreparedStatement stmt = conexion.prepareStatement("DELETE FROM cliente WHERE id_cliente = ?")) {
                stmt.setInt(1, idCliente);
                stmt.executeUpdate();
                return null;
            } catch (SQLException ex) {
                conexion.rollback(punto);
                return ex;
            }
        });

        assertNotNull(sqlEx, "El trigger debe impedir DELETE directo cuando el cliente tiene ventas");
        assertEquals("P0001", sqlEx.getSQLState());
        assertTrue(sqlEx.getMessage().contains("tiene ventas registradas"), sqlEx.getMessage());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cliente_dni WHERE id_cliente = ?", Integer.class, idCliente));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM cliente WHERE id_cliente = ?", Integer.class, idCliente));
    }

    private ClienteFormulario formulario(String tipo, String numero, String nombre) {
        String numLimpio = numero.strip();
        String tel = "9" + String.format("%08d", Math.abs(numLimpio.hashCode()) % 100000000);
        return new ClienteFormulario(tipo, numero, nombre, tel, "cli_" + numLimpio + "@example.com");
    }
}
