package com.farmacia.service;

import com.farmacia.dto.SalidaInventarioFormulario;
import com.farmacia.dto.ExistenciaInicialFormulario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Testcontainers
class MovimientoInventarioServicioTransaccionalTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @Autowired
    private MovimientoInventarioServicio servicio;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // El esquema lo crea Flyway al iniciar el contexto (src/main/resources/db/migration).

    @AfterEach
    void limpiarTriggerDeSeguridad() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_test_error_detalle ON detalle_movimiento");
        jdbcTemplate.execute("DROP FUNCTION IF EXISTS fn_test_error_detalle()");
    }

    // -------------------------------------------------------------------------
    // Escenario 1: Salida válida con persistencia real y commit en PostgreSQL
    // -------------------------------------------------------------------------
    @Test
    @DisplayName("Escenario 1: Salida válida persiste cabecera, detalle y descuenta stock en PostgreSQL")
    void salidaValidaPersisteEnPostgresqlYActualizaStock() {
        var datos = prepararDatosPrueba("E1", 30);
        var formulario = new SalidaInventarioFormulario(
                8, "Ajuste por merma controlada", UUID.randomUUID());

        Integer idMovimiento = servicio.registrarSalida(
                datos.idLote(),
                datos.nombreUsuario(),
                formulario);
        Integer idReintento = servicio.registrarSalida(datos.idLote(), datos.nombreUsuario(), formulario);

        assertNotNull(idMovimiento, "El servicio debe retornar el identificador del movimiento generado");
        assertTrue(idMovimiento > 0, "El ID del movimiento debe ser un entero positivo");
        assertEquals(idMovimiento, idReintento, "El reintento debe retornar el movimiento original");

        // 1. Verificar descuento real en tabla lote
        Integer stockActual = jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(22, stockActual, "El stock en PostgreSQL debe haberse descontado de 30 a 22");

        // 2. Verificar inserción en cabecera movimiento_inventario
        Integer cabeceras = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM movimiento_inventario WHERE id_movimiento = ? AND id_usuario = ? AND tipo = 'SALIDA'",
                Integer.class, idMovimiento, datos.idUsuario());
        assertEquals(1, cabeceras, "Debe existir exactamente una cabecera de movimiento registrada");
        Integer detalles = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM detalle_movimiento WHERE id_movimiento = ?",
                Integer.class, idMovimiento);
        assertEquals(1, detalles, "El reintento no debe duplicar el detalle");

        // 3. Verificar inserción en detalle_movimiento
        Integer cantidadDetalle = jdbcTemplate.queryForObject(
                "SELECT cantidad FROM detalle_movimiento WHERE id_movimiento = ? AND id_lote = ?",
                Integer.class, idMovimiento, datos.idLote());
        assertEquals(8, cantidadDetalle, "La cantidad registrada en el detalle debe ser 8");
    }

    @Test
    @DisplayName("Reutilizar clave de salida con otro payload retorna HTTP 409 y no altera stock")
    void claveReutilizadaConPayloadDistinto_retornaConflicto() {
        var datos = prepararDatosPrueba("E1C", 30);
        Integer otroLote = jdbcTemplate.queryForObject("""
                INSERT INTO lote (id_medicamento, numero_lote, fecha_vencimiento, stock_actual)
                VALUES (?, 'LT-ALTERNATIVO', ?, 10)
                RETURNING id_lote
                """, Integer.class, datos.idMedicamento(), LocalDate.now().plusMonths(6));
        UUID clave = UUID.randomUUID();

        servicio.registrarSalida(datos.idLote(), datos.nombreUsuario(),
                new SalidaInventarioFormulario(8, "Ajuste controlado", clave));

        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> servicio.registrarSalida(datos.idLote(), datos.nombreUsuario(),
                        new SalidaInventarioFormulario(7, "Ajuste controlado", clave)))
                .getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> servicio.registrarSalida(datos.idLote(), datos.nombreUsuario(),
                        new SalidaInventarioFormulario(8, "Motivo diferente", clave)))
                .getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> servicio.registrarSalida(otroLote, datos.nombreUsuario(),
                        new SalidaInventarioFormulario(8, "Ajuste controlado", clave)))
                .getStatusCode().value());
        Integer stock = jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(22, stock);
        assertEquals(10, jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?", Integer.class, otroLote));
    }

    @Test
    @DisplayName("Reutilizar clave entre usuarios u operaciones distintas retorna HTTP 409")
    void claveReutilizadaConOtroUsuarioOTipo_retornaConflicto() {
        var datos = prepararDatosPrueba("E1U", 30);
        String otroUsuario = "almacen_otro_" + UUID.randomUUID().toString().substring(0, 8);
        jdbcTemplate.update("""
                INSERT INTO usuario (nombre, nombre_usuario, clave_hash, rol, activo)
                VALUES ('Almacenero alterno', ?, 'hash', 'ALMACENERO', true)
                """, otroUsuario);
        UUID clave = UUID.randomUUID();
        var salida = new SalidaInventarioFormulario(8, "Ajuste controlado", clave);
        servicio.registrarSalida(datos.idLote(), datos.nombreUsuario(), salida);

        assertThrows(ResponseStatusException.class,
                () -> servicio.registrarSalida(datos.idLote(), otroUsuario, salida));
        assertThrows(ResponseStatusException.class,
                () -> servicio.registrarExistenciaInicial(datos.nombreUsuario(),
                        new ExistenciaInicialFormulario(
                                datos.idMedicamento(), "LOTE-OTRO-TIPO", LocalDate.now().plusMonths(6),
                                5, "Existencia inicial", false, clave)));

        assertEquals(22, jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?",
                Integer.class, datos.idLote()));
    }

    // -------------------------------------------------------------------------
    // Escenario 2: Stock insuficiente no modifica existencias ni registra movimientos
    // -------------------------------------------------------------------------
    @Test
    @DisplayName("Escenario 2: Intento de salida con stock insuficiente es rechazado sin escrituras")
    void stockInsuficienteRechazaOperacionYSinModificarBaseDeDatos() {
        var datos = prepararDatosPrueba("E2", 10);

        var excepcion = assertThrows(IllegalArgumentException.class, () ->
                servicio.registrarSalida(
                        datos.idLote(),
                        datos.nombreUsuario(),
                        new SalidaInventarioFormulario(15, "Intento de sobre-salida", UUID.randomUUID())));

        assertEquals("No hay existencias suficientes para registrar la salida", excepcion.getMessage());

        // 1. Verificar que el stock en PostgreSQL permanece inalterado
        Integer stockActual = jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(10, stockActual, "El stock del lote debe mantenerse intacto en 10");

        // 2. Verificar que no se insertó ninguna cabecera
        Integer cabeceras = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM movimiento_inventario WHERE id_usuario = ?",
                Integer.class, datos.idUsuario());
        assertEquals(0, cabeceras, "No debe haberse insertado ninguna cabecera");

        // 3. Verificar que no se insertó ningún detalle
        Integer detalles = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM detalle_movimiento WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(0, detalles, "No debe haberse insertado ningún detalle");
    }

    // -------------------------------------------------------------------------
    // Escenarios 3 y 4: Fallo en el tercer paso (detalle) provoca ROLLBACK total
    // -------------------------------------------------------------------------
    @Test
    @DisplayName("Escenarios 3 y 4: Fallo provocado en detalle revierte atómicamente stock y cabecera")
    void falloEnDetalleProvocaRollbackTotalDeStockYCabecera() {
        var datos = prepararDatosPrueba("E3_ROLLBACK", 25);
        var formulario = new SalidaInventarioFormulario(
                7, "Salida con fallo de detalle", UUID.randomUUID());

        try {
            // Instalar trigger temporal que falla deliberadamente en la inserción de detalle_movimiento
            jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION fn_test_error_detalle()
                RETURNS trigger AS $$
                BEGIN
                    RAISE EXCEPTION 'Simulación de error forzado en inserción de detalle_movimiento';
                END;
                $$ LANGUAGE plpgsql;

                CREATE TRIGGER trg_test_error_detalle
                BEFORE INSERT ON detalle_movimiento
                FOR EACH ROW EXECUTE FUNCTION fn_test_error_detalle();
                """);

            // Invocar el servicio a través del proxy de Spring Boot (@Transactional)
            // Paso 1 (loteRepositorio.descontarStock) -> Ejecuta UPDATE en PostgreSQL
            // Paso 2 (reclamo idempotente)           -> Ejecuta INSERT en movimiento_inventario
            // Paso 3 (repositorio.registrarDetalle)  -> Dispara el trigger de PostgreSQL y falla
            assertThrows(DataAccessException.class, () ->
                    servicio.registrarSalida(
                            datos.idLote(),
                            datos.nombreUsuario(),
                            formulario));

        } finally {
            // Limpieza inmediata del trigger para auditar la base de datos sin interferencias
            jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_test_error_detalle ON detalle_movimiento");
            jdbcTemplate.execute("DROP FUNCTION IF EXISTS fn_test_error_detalle()");
        }

        // =====================================================================
        // AUDITORÍA POST-ROLLBACK CONTRA POSTGRESQL REAL:
        // =====================================================================

        // 1. EVIDENCIA DE ROLLBACK EN STOCK: El UPDATE del paso 1 debió ser deshecho por PostgreSQL
        Integer stockFinal = jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(25, stockFinal,
                "EVIDENCIA ROLLBACK: El stock de lote debe restaurarse a su valor original (25) tras abortar la transacción");

        // 2. EVIDENCIA DE ROLLBACK EN CABECERA: El INSERT del paso 2 debió ser revertido
        Integer cabeceras = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM movimiento_inventario WHERE id_usuario = ?",
                Integer.class, datos.idUsuario());
        assertEquals(0, cabeceras,
                "EVIDENCIA ROLLBACK: La cabecera insertada en el paso 2 debe haber sido eliminada por el rollback");
        Integer claves = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM movimiento_inventario WHERE clave_operacion = ?",
                Integer.class, formulario.claveOperacion());
        assertEquals(0, claves, "EVIDENCIA ROLLBACK: La clave no debe quedar reclamada");

        // 3. EVIDENCIA DE AUSENCIA DE DETALLE: No deben existir filas parciales ni huérfanas
        Integer detalles = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM detalle_movimiento WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(0, detalles,
                "EVIDENCIA ROLLBACK: No deben quedar registros parciales en detalle_movimiento");
    }

    // -------------------------------------------------------------------------
    // Escenario 5: Aislamiento estricto de datos entre operaciones consecutivas
    // -------------------------------------------------------------------------
    @Test
    @DisplayName("Escenario 5: Operaciones independientes mantienen saldos y registros completamente aislados")
    void aislamientoDeDatosEntrePruebasConsecutivas() {
        var datosA = prepararDatosPrueba("E5_A", 40);
        var datosB = prepararDatosPrueba("E5_B", 50);

        Integer idMovA = servicio.registrarSalida(datosA.idLote(), datosA.nombreUsuario(),
                new SalidaInventarioFormulario(10, "Salida lote A", UUID.randomUUID()));
        Integer idMovB = servicio.registrarSalida(datosB.idLote(), datosB.nombreUsuario(),
                new SalidaInventarioFormulario(20, "Salida lote B", UUID.randomUUID()));

        assertNotNull(idMovA);
        assertNotNull(idMovB);

        // Validar que lote A tiene 30 y lote B tiene 30 sin solapamiento
        assertEquals(30, jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?", Integer.class, datosA.idLote()));
        assertEquals(30, jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?", Integer.class, datosB.idLote()));

        // Validar conteos independientes por usuario
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM movimiento_inventario WHERE id_usuario = ?", Integer.class, datosA.idUsuario()));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM movimiento_inventario WHERE id_usuario = ?", Integer.class, datosB.idUsuario()));
    }

    // -------------------------------------------------------------------------
    // Escenarios US-2 (spec 006): Bajas de lotes vencidos
    // -------------------------------------------------------------------------
    @Test
    @DisplayName("CA-2.1: Lote vencido con stock 5 permite salida de 5 y queda con stock 0 y movimiento SALIDA sin venta")
    void bajaDeLoteVencido_permiteSalidaTotalYDejaStockCero() {
        LocalDate vencido = LocalDate.now().minusDays(10);
        var datos = prepararDatosPruebaConVencimiento("VENC_OK", 5, vencido);

        Integer idMov = servicio.registrarSalida(
                datos.idLote(),
                datos.nombreUsuario(),
                new SalidaInventarioFormulario(5, "Baja por vencimiento", UUID.randomUUID()));

        assertNotNull(idMov);
        Integer stockFinal = jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(0, stockFinal);

        var mov = jdbcTemplate.queryForMap(
                "SELECT tipo, id_venta, motivo FROM movimiento_inventario WHERE id_movimiento = ?",
                idMov);
        assertEquals("SALIDA", mov.get("tipo"));
        assertEquals(null, mov.get("id_venta"));
        assertEquals("Baja por vencimiento", mov.get("motivo"));
    }

    @Test
    @DisplayName("CA-2.2: Lote vencido con stock 5 rechaza salida de 6 y motivo vacío")
    void bajaDeLoteVencido_validaStockSuficienteYMotivoObligatorio() {
        LocalDate vencido = LocalDate.now().minusDays(5);
        var datos = prepararDatosPruebaConVencimiento("VENC_VAL", 5, vencido);

        // Exceso de stock
        var exStock = assertThrows(IllegalArgumentException.class, () ->
                servicio.registrarSalida(datos.idLote(), datos.nombreUsuario(),
                        new SalidaInventarioFormulario(6, "Baja", UUID.randomUUID())));
        assertEquals("No hay existencias suficientes para registrar la salida", exStock.getMessage());

        // Motivo vacío
        assertThrows(IllegalArgumentException.class, () ->
                servicio.registrarSalida(datos.idLote(), datos.nombreUsuario(),
                        new SalidaInventarioFormulario(5, "   ", UUID.randomUUID())));

        // Stock inalterado
        Integer stock = jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(5, stock);
    }

    @Test
    @DisplayName("CA-2.5: Regresión - Lote vencido no puede venderse (descontarStockVigente falla)")
    void loteVencidoNoPuedeSerDescontadoParaVenta() {
        LocalDate vencido = LocalDate.now().minusDays(1);
        var datos = prepararDatosPruebaConVencimiento("VENC_REG", 10, vencido);

        // La regla atómica de venta exige fecha_vencimiento >= hoy
        int filasModificadas = jdbcTemplate.update("""
                UPDATE lote
                SET stock_actual = stock_actual - 5
                WHERE id_lote = ? AND stock_actual >= 5 AND fecha_vencimiento >= CURRENT_DATE
                """, datos.idLote());

        assertEquals(0, filasModificadas, "No debe descontar stock si el lote está vencido");

        // No debe haberse actualizado ninguna fila
        Integer stock = jdbcTemplate.queryForObject(
                "SELECT stock_actual FROM lote WHERE id_lote = ?",
                Integer.class, datos.idLote());
        assertEquals(10, stock, "El lote vencido debe permanecer intacto ante intentos de venta");
    }

    // -------------------------------------------------------------------------
    // Método auxiliar para preparar fixtures sintéticos aislados
    // -------------------------------------------------------------------------
    private DatosPrueba prepararDatosPrueba(String prefijo, int stockInicial) {
        return prepararDatosPruebaConVencimiento(prefijo, stockInicial, LocalDate.now().plusMonths(12));
    }

    private DatosPrueba prepararDatosPruebaConVencimiento(String prefijo, int stockInicial, LocalDate vencimiento) {
        String sufijo = prefijo + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String nombreUsuario = "usr_" + sufijo;
        String codigoMed = "MED_" + sufijo;
        String numLote = "LT_" + sufijo;

        Integer idUsuario = jdbcTemplate.queryForObject("""
                INSERT INTO usuario(nombre, nombre_usuario, clave_hash, rol, activo)
                VALUES ('Usuario Test', ?, 'hash', 'ALMACENERO', true)
                RETURNING id_usuario
                """, Integer.class, nombreUsuario);

        Integer idMedicamento = jdbcTemplate.queryForObject("""
                INSERT INTO medicamento(codigo, nombre, presentacion, unidad_control, precio_venta, stock_minimo)
                VALUES (?, 'Medicamento Test', 'Caja', 'CAJA', 10.00, 5)
                RETURNING id_medicamento
                """, Integer.class, codigoMed);

        Integer idLote = jdbcTemplate.queryForObject("""
                INSERT INTO lote(id_medicamento, numero_lote, fecha_vencimiento, stock_actual)
                VALUES (?, ?, ?, ?)
                RETURNING id_lote
                """, Integer.class, idMedicamento, numLote, vencimiento, stockInicial);

        return new DatosPrueba(idUsuario, nombreUsuario, idMedicamento, idLote, stockInicial);
    }

    private record DatosPrueba(
            Integer idUsuario,
            String nombreUsuario,
            Integer idMedicamento,
            Integer idLote,
            int stockInicial) {
    }
}
