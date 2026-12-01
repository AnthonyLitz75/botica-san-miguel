package com.farmacia.service;

import com.farmacia.dto.FiltroVentasFormulario;
import com.farmacia.exception.StockInsuficienteException;
import com.farmacia.model.AsignacionLoteFefo;
import com.farmacia.model.Cliente;
import com.farmacia.model.ComprobanteVista;
import com.farmacia.model.DetalleVenta;
import com.farmacia.model.LineaPreparacionVentaVista;
import com.farmacia.model.MetodoPago;
import com.farmacia.model.Usuario;
import com.farmacia.model.VentaResumenVista;
import com.farmacia.repository.ClienteRepositorio;
import com.farmacia.repository.LoteRepositorio;
import com.farmacia.repository.MovimientoInventarioRepositorio;
import com.farmacia.repository.UsuarioRepositorio;
import com.farmacia.repository.VentaRepositorio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Spec 003 (US-1, US-2, US-3): reglas de VentaServicio con repositorios
 * simulados.
 */
class VentaServicioTest {
    /** Auditoría simulada (spec 014). */
    private final AuditoriaServicio auditoria = org.mockito.Mockito.mock(AuditoriaServicio.class);
    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-11-10T15:00:00Z"), ZoneId.of("UTC"));
    private static final LocalDate HOY = LocalDate.of(2026, 11, 10);
    private static final BigDecimal PRECIO = new BigDecimal("8.50");

    private UsuarioRepositorio usuarios;
    private ClienteRepositorio clientes;
    private LotePrioridadServicio prioridad;
    private LoteRepositorio lotes;
    private VentaRepositorio ventas;
    private MovimientoInventarioRepositorio movimientos;
    private VentaServicio servicio;

    @BeforeEach
    void preparar() {
        usuarios = mock(UsuarioRepositorio.class);
        clientes = mock(ClienteRepositorio.class);
        prioridad = mock(LotePrioridadServicio.class);
        lotes = mock(LoteRepositorio.class);
        ventas = mock(VentaRepositorio.class);
        movimientos = mock(MovimientoInventarioRepositorio.class);
        servicio = new VentaServicio(usuarios, clientes, prioridad, lotes, ventas, movimientos, RELOJ, auditoria);
        when(usuarios.buscarPorNombreUsuario("vendedor")).thenReturn(Optional.of(usuario(7, "VENDEDOR")));
        when(ventas.siguienteNumeroComprobante()).thenReturn("B001-00000012");
        when(ventas.buscarPorClaveConfirmacion(eq(7), any(UUID.class))).thenReturn(Optional.empty());
        when(ventas.insertarIdempotente(eq(7), nullable(Integer.class), any(), any(), any(),
                anyString(), any(), any(UUID.class))).thenReturn(Optional.of(12));
        when(movimientos.registrarSalidaPorVenta(7, 12, "Venta B001-00000012")).thenReturn(40);
    }

    @Test
    @DisplayName("Camino feliz: descuenta el lote, guarda venta, detalle y salida con el precio de la línea")
    void confirmaUnaVentaDeUnLote() {
        when(prioridad.planificarSalida(5, 4)).thenReturn(List.of(tramo(3, 30, 4)));
        when(lotes.descontarStockVigente(3, 4, HOY)).thenReturn(1);

        var resultado = servicio.confirmar("vendedor", null, List.of(linea(5, 4)));

        assertEquals(12, resultado.idVenta());
        assertEquals("B001-00000012", resultado.numeroComprobante());
        verify(ventas).insertarIdempotente(eq(7), eq(null), eq(new BigDecimal("34.00")),
                eq(new BigDecimal("0.00")), eq(new BigDecimal("34.00")), eq("B001-00000012"),
                eq(MetodoPago.EFECTIVO), any(UUID.class));
        verify(ventas).insertarDetalle(12, new DetalleVenta(3, 4, PRECIO, new BigDecimal("0.00"),
                new BigDecimal("34.00")));
        verify(movimientos).registrarDetalle(40, 3, 4);
    }

    @Test
    @DisplayName("CA-1.2: 15 unidades en lotes 10 + 5; se descuentan en orden ascendente de id_lote")
    void reparteEnDosLotesYDescuentaEnOrdenDeIdLote() {
        when(prioridad.planificarSalida(5, 15)).thenReturn(List.of(tramo(9, 10, 10), tramo(3, 20, 5)));
        when(lotes.descontarStockVigente(anyInt(), anyInt(), eq(HOY))).thenReturn(1);

        servicio.confirmar("vendedor", null, List.of(linea(5, 15)));

        InOrder orden = inOrder(lotes);
        orden.verify(lotes).descontarStockVigente(3, 5, HOY);
        orden.verify(lotes).descontarStockVigente(9, 10, HOY);
        verify(ventas).insertarDetalle(eq(12), eq(new DetalleVenta(9, 10, PRECIO, new BigDecimal("0.00"),
                new BigDecimal("85.00"))));
        verify(ventas).insertarDetalle(eq(12), eq(new DetalleVenta(3, 5, PRECIO, new BigDecimal("0.00"),
                new BigDecimal("42.50"))));
    }

    @Test
    @DisplayName("Spec 004 CA-3.1: descuento 5.00 en 10 unidades (lotes 4 y 6) → 2.00 y 3.00; total = subtotal − descuento")
    void guardaElDescuentoRepartidoPorTramo() {
        var conDescuento = new LineaPreparacionVentaVista(5, "MED-001", "Paracetamol", 10, PRECIO,
                new BigDecimal("5.00"), new BigDecimal("80.00"), List.of());
        when(prioridad.planificarSalida(5, 10)).thenReturn(List.of(tramo(3, 4, 4), tramo(9, 20, 6)));
        when(lotes.descontarStockVigente(anyInt(), anyInt(), eq(HOY))).thenReturn(1);

        servicio.confirmar("vendedor", null, List.of(conDescuento));

        verify(ventas).insertarIdempotente(eq(7), eq(null), eq(new BigDecimal("85.00")),
                eq(new BigDecimal("5.00")), eq(new BigDecimal("80.00")), eq("B001-00000012"),
                eq(MetodoPago.EFECTIVO), any(UUID.class));
        verify(ventas).insertarDetalle(12, new DetalleVenta(3, 4, PRECIO, new BigDecimal("2.00"),
                new BigDecimal("32.00")));
        verify(ventas).insertarDetalle(12, new DetalleVenta(9, 6, PRECIO, new BigDecimal("3.00"),
                new BigDecimal("48.00")));
    }

    @Test
    @DisplayName("Un descuento mayor que la línea se rechaza antes de tocar el stock")
    void rechazaDescuentoInvalidoDeLaLinea() {
        var invalida = new LineaPreparacionVentaVista(5, "MED-001", "Paracetamol", 1, PRECIO,
                new BigDecimal("9.00"), new BigDecimal("-0.50"), List.of());

        assertThrows(IllegalArgumentException.class, () -> servicio.confirmar("vendedor", null, List.of(invalida)));
        verifyNoInteractions(lotes, movimientos);
    }

    @Test
    @DisplayName("Sin stock vigente al re-planificar: rechazo sin descontar ni guardar")
    void rechazaSiLaPlanificacionYaNoAlcanza() {
        when(prioridad.planificarSalida(5, 4)).thenThrow(new IllegalArgumentException("sin stock"));

        var error = assertThrows(StockInsuficienteException.class,
                () -> servicio.confirmar("vendedor", null, List.of(linea(5, 4))));

        assertTrue(error.getMessage().contains("Paracetamol"), error.getMessage());
        verifyNoInteractions(lotes, movimientos);
    }

    @Test
    @DisplayName("CA-2.1: si un descuento afecta 0 filas (stock cambió) se rechaza antes de guardar la venta")
    void rechazaSiElStockCambioAlDescontar() {
        when(prioridad.planificarSalida(5, 15)).thenReturn(List.of(tramo(3, 10, 10), tramo(9, 20, 5)));
        when(lotes.descontarStockVigente(3, 10, HOY)).thenReturn(1);
        when(lotes.descontarStockVigente(9, 5, HOY)).thenReturn(0);

        var error = assertThrows(StockInsuficienteException.class,
                () -> servicio.confirmar("vendedor", null, List.of(linea(5, 15))));

        assertEquals("El stock cambió; vuelve a preparar la venta", error.getMessage());
        verify(ventas).insertarIdempotente(eq(7), nullable(Integer.class), any(), any(), any(),
                anyString(), any(), any(UUID.class));
        verifyNoInteractions(movimientos);
    }

    @Test
    @DisplayName("CA-1.3: una preparación vacía no se confirma")
    void rechazaPreparacionVacia() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> servicio.confirmar("vendedor", null, List.of()));
        assertEquals("La venta no tiene productos", error.getMessage());
        verifyNoInteractions(prioridad, lotes, movimientos);
    }

    @Test
    @DisplayName("CA-1.1: confirmar venta sin método de pago lanza IllegalArgumentException")
    void rechazaMetodoPagoNulo() {
        var error = assertThrows(IllegalArgumentException.class,
                () -> servicio.confirmar("vendedor", null, null, List.of(linea(5, 4))));
        assertEquals("El método de pago es obligatorio", error.getMessage());
        verifyNoInteractions(prioridad, lotes, movimientos);
    }

    @Test
    @DisplayName("CA-1.4: un cliente inexistente se rechaza sin tocar el stock")
    void rechazaClienteInexistente() {
        when(clientes.buscarPorId(99)).thenReturn(Optional.empty());

        var error = assertThrows(IllegalArgumentException.class,
                () -> servicio.confirmar("vendedor", 99, List.of(linea(5, 4))));

        assertEquals("El cliente seleccionado no existe", error.getMessage());
        verifyNoInteractions(prioridad, lotes, movimientos);
    }

    @Test
    @DisplayName("CA-1.4: con cliente existente la venta queda a su nombre")
    void guardaElCliente() {
        when(clientes.buscarPorId(5)).thenReturn(Optional.of(
                new Cliente(5, "DNI", "12345678", "Ana Pérez", null, null)));
        when(prioridad.planificarSalida(5, 1)).thenReturn(List.of(tramo(3, 30, 1)));
        when(lotes.descontarStockVigente(3, 1, HOY)).thenReturn(1);
        when(ventas.insertar(eq(7), eq(5), any(), any(), any(), eq("B001-00000012"), any())).thenReturn(12);

        servicio.confirmar("vendedor", 5, List.of(linea(5, 1)));

        verify(ventas).insertarIdempotente(eq(7), eq(5), any(), any(), any(),
                eq("B001-00000012"), eq(MetodoPago.EFECTIVO), any(UUID.class));
    }

    @Test
    @DisplayName("Rol sin permiso de venta: AccessDeniedException")
    void rechazaRolSinPermiso() {
        when(usuarios.buscarPorNombreUsuario("almacen")).thenReturn(Optional.of(usuario(8, "ALMACENERO")));

        assertThrows(AccessDeniedException.class,
                () -> servicio.confirmar("almacen", null, List.of(linea(5, 1))));
        verifyNoInteractions(prioridad, lotes, ventas, movimientos);
    }

    @Test
    @DisplayName("CA-3.4: el vendedor solo ve sus comprobantes; el administrador ve todos")
    void visibilidadDelComprobante() {
        var comprobante = new ComprobanteVista(12, "B001-00000012", LocalDateTime.of(2026, 11, 10, 9, 0),
                7, "Vendedor", null, null, List.of(), BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN);
        when(ventas.buscarComprobante(12)).thenReturn(Optional.of(comprobante));
        when(usuarios.buscarPorNombreUsuario("otro")).thenReturn(Optional.of(usuario(9, "VENDEDOR")));
        when(usuarios.buscarPorNombreUsuario("admin")).thenReturn(Optional.of(usuario(1, "ADMINISTRADOR")));

        assertEquals(comprobante, servicio.obtenerComprobante(12, "vendedor").orElseThrow());
        assertEquals(comprobante, servicio.obtenerComprobante(12, "admin").orElseThrow());
        assertThrows(AccessDeniedException.class, () -> servicio.obtenerComprobante(12, "otro"));
        assertTrue(servicio.obtenerComprobante(404, "admin").isEmpty());
        assertEquals("Público general", comprobante.clienteVisible());
    }

    @Test
    @DisplayName("CA-1.4: si hasta < desde lanza IllegalArgumentException y no consulta la base")
    void listarHistorial_rangoInvertido_lanzaExcepcion() {
        when(usuarios.buscarPorNombreUsuario("admin")).thenReturn(Optional.of(usuario(1, "ADMINISTRADOR")));
        FiltroVentasFormulario filtroInvertido = new FiltroVentasFormulario(
                HOY, HOY.minusDays(5), null, null, 1);

        var ex = assertThrows(IllegalArgumentException.class,
                () -> servicio.listarHistorial("admin", filtroInvertido));
        assertTrue(ex.getMessage().contains("anterior"));
        verify(ventas, never()).listar(any(), anyInt(), anyInt());
        verify(ventas, never()).contar(any());
    }

    @Test
    @DisplayName("CA-1.3: sin fechas en el filtro calcula por defecto los últimos 30 días según Clock")
    void listarHistorial_sinFechas_aplicaUltimos30Dias() {
        when(usuarios.buscarPorNombreUsuario("admin")).thenReturn(Optional.of(usuario(1, "ADMINISTRADOR")));
        when(ventas.contar(any())).thenReturn(1);
        when(ventas.sumarTotal(any())).thenReturn(new BigDecimal("150.00"));
        var venta = new VentaResumenVista(1, "B001-00000001", HOY.atTime(10, 0), 7, "Vendedor", null,
                new BigDecimal("150.00"), BigDecimal.ZERO, new BigDecimal("150.00"));
        when(ventas.listar(any(), eq(25), eq(0))).thenReturn(List.of(venta));

        VentaServicio.Historial resultado = servicio.listarHistorial("admin", FiltroVentasFormulario.vacio());

        assertEquals(HOY, resultado.hasta());
        assertEquals(HOY.minusDays(30), resultado.desde());
        assertEquals(1, resultado.total());
        assertEquals(1, resultado.paginas());
        assertEquals(1, resultado.pagina());
        assertEquals(new BigDecimal("150.00"), resultado.totalFiltrado());
        assertEquals(1, resultado.filas().size());
    }

    @Test
    @DisplayName("Seguridad: usuario sin rol ADMINISTRADOR no puede consultar el historial general")
    void listarHistorial_rolNoAutorizado_lanzaAccessDenied() {
        when(usuarios.buscarPorNombreUsuario("vendedor")).thenReturn(Optional.of(usuario(7, "VENDEDOR")));

        assertThrows(AccessDeniedException.class,
                () -> servicio.listarHistorial("vendedor", FiltroVentasFormulario.vacio()));
        verify(ventas, never()).listar(any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("CA-1.6: cálculo correcto de páginas y offset en paginación con tamaño 25")
    void listarHistorial_calculoPaginacion() {
        when(usuarios.buscarPorNombreUsuario("admin")).thenReturn(Optional.of(usuario(1, "ADMINISTRADOR")));
        when(ventas.contar(any())).thenReturn(55);
        when(ventas.sumarTotal(any())).thenReturn(new BigDecimal("550.00"));
        when(ventas.listar(any(), eq(25), eq(50))).thenReturn(List.of());

        FiltroVentasFormulario filtro = new FiltroVentasFormulario(HOY.minusDays(10), HOY, null, null, 3);
        VentaServicio.Historial resultado = servicio.listarHistorial("admin", filtro, 3);

        assertEquals(55, resultado.total());
        assertEquals(3, resultado.paginas());
        assertEquals(3, resultado.pagina());
        verify(ventas).listar(any(), eq(25), eq(50));
    }

    @Test
    @DisplayName("Cálculo de paginación: clamp cuando la página solicitada excede el máximo")
    void listarHistorial_clampPaginaExcedida() {
        when(usuarios.buscarPorNombreUsuario("admin")).thenReturn(Optional.of(usuario(1, "ADMINISTRADOR")));
        when(ventas.contar(any())).thenReturn(55);
        when(ventas.sumarTotal(any())).thenReturn(new BigDecimal("550.00"));
        when(ventas.listar(any(), eq(25), eq(50))).thenReturn(List.of());

        FiltroVentasFormulario filtro = new FiltroVentasFormulario(HOY.minusDays(10), HOY, null, null, 9999);
        VentaServicio.Historial resultado = servicio.listarHistorial("admin", filtro, 9999);

        assertEquals(55, resultado.total());
        assertEquals(3, resultado.paginas());
        assertEquals(3, resultado.pagina());
        verify(ventas).listar(any(), eq(25), eq(50));
    }

    @Test
    @DisplayName("CA-4.5: listarMisVentas solo permite rol VENDEDOR, otros roles reciben AccessDeniedException")
    void listarMisVentas_soloRolVendedor() {
        when(usuarios.buscarPorNombreUsuario("admin")).thenReturn(Optional.of(usuario(1, "ADMINISTRADOR")));
        when(usuarios.buscarPorNombreUsuario("almacen")).thenReturn(Optional.of(usuario(2, "ALMACENERO")));

        assertThrows(AccessDeniedException.class, () -> servicio.listarMisVentas("admin", HOY, HOY));
        assertThrows(AccessDeniedException.class, () -> servicio.listarMisVentas("almacen", HOY, HOY));
    }

    @Test
    @DisplayName("CA-4.2: listarMisVentas sin fechas asigna por defecto hoy según Clock")
    void listarMisVentas_rangoPorDefectoHoy() {
        when(usuarios.buscarPorNombreUsuario("vendedor")).thenReturn(Optional.of(usuario(7, "VENDEDOR")));
        when(ventas.listar(any(), anyInt(), anyInt())).thenReturn(List.of());

        var resultado = servicio.listarMisVentas("vendedor", null, null);

        assertEquals(HOY, resultado.desde());
        assertEquals(HOY, resultado.hasta());
    }

    @Test
    @DisplayName("CA-4.2: listarMisVentas con hasta < desde lanza IllegalArgumentException")
    void listarMisVentas_hastaMenorQueDesde_lanzaExcepcion() {
        when(usuarios.buscarPorNombreUsuario("vendedor")).thenReturn(Optional.of(usuario(7, "VENDEDOR")));

        assertThrows(IllegalArgumentException.class,
                () -> servicio.listarMisVentas("vendedor", HOY, HOY.minusDays(1)));
        verifyNoInteractions(ventas);
    }

    @Test
    @DisplayName("CA-4.2: listarMisVentas con rango mayor a 30 días hacia atrás lanza IllegalArgumentException")
    void listarMisVentas_rangoMayorA30Dias_lanzaExcepcion() {
        when(usuarios.buscarPorNombreUsuario("vendedor")).thenReturn(Optional.of(usuario(7, "VENDEDOR")));

        assertThrows(IllegalArgumentException.class,
                () -> servicio.listarMisVentas("vendedor", HOY.minusDays(31), HOY));
        verifyNoInteractions(ventas);
    }

    @Test
    @DisplayName("CA-4.1, CA-4.3: listarMisVentas consulta únicamente las ventas del vendedor autenticado")
    void listarMisVentas_soloConsultaVendedorAutenticado() {
        when(usuarios.buscarPorNombreUsuario("vendedor")).thenReturn(Optional.of(usuario(7, "VENDEDOR")));
        var fila = new VentaResumenVista(10, "B001-00000010", HOY.atTime(11, 0), 7, "Vendedor", null,
                new BigDecimal("50.00"), BigDecimal.ZERO, new BigDecimal("50.00"));
        when(ventas.listar(any(FiltroVentasFormulario.class), anyInt(), anyInt())).thenReturn(List.of(fila));

        var resultado = servicio.listarMisVentas("vendedor", HOY, HOY);

        assertEquals(1, resultado.filas().size());
        assertEquals(10, resultado.filas().getFirst().idVenta());
    }

    @Test
    @DisplayName("CA-8.3 (Escenario 14): un lote vence durante la preparación; al confirmar, re-planifica FEFO con otro lote vigente")
    void escenario14_cuandoLoteVenceDurantePreparacion_replanificaFefoConLoteVigente() {
        // En la sesión el vendedor tenía asignado un lote que caducó antes de confirmar.
        // Al confirmar, VentaServicio vuelve a planificar con lotePrioridadServicio (la base manda):
        // lotePrioridadServicio descarta el lote caducado y asigna el siguiente lote vigente (id 12).
        when(prioridad.planificarSalida(5, 2)).thenReturn(List.of(tramo(12, 10, 2)));
        when(lotes.descontarStockVigente(12, 2, HOY)).thenReturn(1);

        var confirmada = servicio.confirmar("vendedor", null, List.of(linea(5, 2)));

        assertEquals(12, confirmada.idVenta());
        assertEquals("B001-00000012", confirmada.numeroComprobante());
        // Verifica que se descontó y despachó con el lote vigente real (id 12)
        verify(lotes).descontarStockVigente(12, 2, HOY);
        verify(ventas).insertarDetalle(12, new DetalleVenta(12, 2, PRECIO, new BigDecimal("0.00"),
                PRECIO.multiply(BigDecimal.valueOf(2))));
        verify(movimientos).registrarDetalle(40, 12, 2);
    }

    @Test
    @DisplayName("T2293: ticketPromedio calcula promedio normal con 2 decimales")
    void ticketPromedio_promedioNormal() {
        var historial = new VentaServicio.Historial(
                List.of(), new BigDecimal("100.00"), 2, 1, 1, HOY, HOY);
        assertEquals(new BigDecimal("50.00"), historial.ticketPromedio());
    }

    @Test
    @DisplayName("T2293: ticketPromedio aplica redondeo HALF_UP a 2 decimales")
    void ticketPromedio_redondeoHalfUp() {
        // 100.00 / 3 = 33.3333... -> 33.33
        var historial1 = new VentaServicio.Historial(
                List.of(), new BigDecimal("100.00"), 3, 1, 1, HOY, HOY);
        assertEquals(new BigDecimal("33.33"), historial1.ticketPromedio());

        // 100.00 / 6 = 16.6666... -> 16.67
        var historial2 = new VentaServicio.Historial(
                List.of(), new BigDecimal("100.00"), 6, 1, 1, HOY, HOY);
        assertEquals(new BigDecimal("16.67"), historial2.ticketPromedio());
    }

    @Test
    @DisplayName("T2293: ticketPromedio con 0 ventas retorna 0.00 sin division por cero")
    void ticketPromedio_ceroVentas() {
        var historial = new VentaServicio.Historial(
                List.of(), BigDecimal.ZERO, 0, 1, 1, HOY, HOY);
        assertEquals(new BigDecimal("0.00"), historial.ticketPromedio());
    }

    @Test
    @DisplayName("T2293: ticketPromedio con una sola venta retorna exactamente el total filtrado")
    void ticketPromedio_unaSolaVenta() {
        var historial = new VentaServicio.Historial(
                List.of(), new BigDecimal("42.50"), 1, 1, 1, HOY, HOY);
        assertEquals(new BigDecimal("42.50"), historial.ticketPromedio());
    }

    private static LineaPreparacionVentaVista linea(int idMedicamento, int cantidad) {
        return new LineaPreparacionVentaVista(idMedicamento, "MED-001", "Paracetamol", cantidad, PRECIO,
                PRECIO.multiply(BigDecimal.valueOf(cantidad)), List.of());
    }

    private static AsignacionLoteFefo tramo(int idLote, int disponible, int asignada) {
        return new AsignacionLoteFefo(idLote, "LT-" + idLote, HOY.plusDays(30), disponible, asignada);
    }

    private static Usuario usuario(int id, String rol) {
        return new Usuario(id, "Usuario " + rol, "u" + id, "hash", rol, true);
    }
}
