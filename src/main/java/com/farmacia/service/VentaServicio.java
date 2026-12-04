package com.farmacia.service;

import com.farmacia.dto.FiltroVentasFormulario;
import com.farmacia.exception.StockInsuficienteException;
import com.farmacia.model.AsignacionLoteFefo;
import com.farmacia.model.ComprobanteVista;
import com.farmacia.model.DetalleVenta;
import com.farmacia.model.LineaPreparacionVentaVista;
import com.farmacia.model.MetodoPago;
import com.farmacia.model.Usuario;
import com.farmacia.model.VentaConfirmadaVista;
import com.farmacia.model.VentaResumenVista;
import com.farmacia.repository.ClienteRepositorio;
import com.farmacia.repository.LoteRepositorio;
import com.farmacia.repository.MovimientoInventarioRepositorio;
import com.farmacia.repository.UsuarioRepositorio;
import com.farmacia.repository.VentaRepositorio;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Confirmación de ventas y emisión del comprobante interno.
 * No depende de la sesión HTTP: recibe las líneas de la preparación y el
 * controlador la vacía
 * solo después de que la transacción se confirma.
 */
@Service
public class VentaServicio {
    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    public static final int VENTAS_POR_PAGINA = 25;

    /**
     * Resultado paginado del historial de ventas con totales y filtros efectivos.
     */
    public record Historial(
            List<VentaResumenVista> filas,
            BigDecimal totalFiltrado,
            int total,
            int pagina,
            int paginas,
            LocalDate desde,
            LocalDate hasta) {

        public BigDecimal ticketPromedio() {
            if (total <= 0 || totalFiltrado == null) {
                return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            }
            return totalFiltrado.divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
        }
    }

    /**
     * Resultado de "Mis ventas" para el vendedor.
     */
    public record MisVentas(
            List<VentaResumenVista> filas,
            LocalDate desde,
            LocalDate hasta,
            int total,
            int pagina,
            int paginas) {
        public MisVentas(List<VentaResumenVista> filas, LocalDate desde, LocalDate hasta) {
            this(filas, desde, hasta, filas != null ? filas.size() : 0, 1, 1);
        }
    }

    private final UsuarioRepositorio usuarioRepositorio;
    private final ClienteRepositorio clienteRepositorio;
    private final LotePrioridadServicio lotePrioridadServicio;
    private final LoteRepositorio loteRepositorio;
    private final VentaRepositorio ventaRepositorio;
    private final MovimientoInventarioRepositorio movimientoRepositorio;
    private final Clock clock;
    private final AuditoriaServicio auditoria;

    public VentaServicio(UsuarioRepositorio usuarioRepositorio, ClienteRepositorio clienteRepositorio,
            LotePrioridadServicio lotePrioridadServicio, LoteRepositorio loteRepositorio,
            VentaRepositorio ventaRepositorio, MovimientoInventarioRepositorio movimientoRepositorio,
            Clock clock, AuditoriaServicio auditoria) {
        this.usuarioRepositorio = usuarioRepositorio;
        this.clienteRepositorio = clienteRepositorio;
        this.lotePrioridadServicio = lotePrioridadServicio;
        this.loteRepositorio = loteRepositorio;
        this.ventaRepositorio = ventaRepositorio;
        this.movimientoRepositorio = movimientoRepositorio;
        this.clock = clock;
        this.auditoria = auditoria;
    }

    /**
     * Convierte la preparación en una venta en una sola transacción: vuelve a
     * planificar FEFO contra
     * la base (la base manda, no la sesión), reparte el descuento de cada línea
     * entre sus lotes
     * ({@link RepartoDescuento}), descuenta cada lote con un UPDATE condicional en
     * orden
     * ascendente de id_lote (evita interbloqueos) y guarda venta, detalles y su
     * movimiento de salida.
     * Cualquier fallo revierte todo.
     */
    @Transactional(rollbackFor = Exception.class)
    public VentaConfirmadaVista confirmar(String nombreUsuario, Integer idCliente,
            List<LineaPreparacionVentaVista> lineas) {
        return confirmar(nombreUsuario, idCliente, MetodoPago.EFECTIVO, lineas);
    }

    @Transactional(rollbackFor = Exception.class)
    public VentaConfirmadaVista confirmar(String nombreUsuario, Integer idCliente, MetodoPago metodoPago,
            List<LineaPreparacionVentaVista> lineas) {
        UUID claveConfirmacion = UUID.randomUUID();
        return confirmar(nombreUsuario, idCliente, metodoPago, claveConfirmacion, claveConfirmacion, lineas);
    }

    @Transactional(rollbackFor = Exception.class)
    public VentaConfirmadaVista confirmar(String nombreUsuario, Integer idCliente, MetodoPago metodoPago,
            UUID claveConfirmacion, UUID clavePreparacion, List<LineaPreparacionVentaVista> lineas) {
        Usuario vendedor = validarVendedor(nombreUsuario);
        validarParametrosConfirmacion(metodoPago, claveConfirmacion);

        var ventaPrevia = verificarIdempotenciaPrevia(
                vendedor, claveConfirmacion, clavePreparacion, idCliente, metodoPago);
        if (ventaPrevia != null) {
            return ventaPrevia;
        }
        validarLineasYCliente(lineas, idCliente);

        // 1. Re-planificar FEFO con el stock actual de la base y repartir el descuento de cada línea.
        PlanificacionVenta plan = planificarTramosFefo(lineas);

        // 2. Reclamar la clave antes del stock. El índice único serializa los reintentos concurrentes.
        String numero = ventaRepositorio.siguienteNumeroComprobante();
        BigDecimal total = plan.subtotal().subtract(plan.descuentoTotal());
        var idVentaInsertado = ventaRepositorio.insertarIdempotente(vendedor.idUsuario(), idCliente,
                plan.subtotal(), plan.descuentoTotal(), total, numero, metodoPago, claveConfirmacion);
        if (idVentaInsertado.isEmpty()) {
            var ventaConcurrente = ventaRepositorio.buscarPorClaveConfirmacion(vendedor.idUsuario(), claveConfirmacion)
                    .orElseThrow(() -> new IllegalStateException(
                            "No se encontró la venta asociada a la clave de confirmación"));
            return devolverVentaExistente(ventaConcurrente, idCliente, metodoPago);
        }
        Integer idVenta = idVentaInsertado.get();

        // 3 y 4. Descontar stock en orden ascendente de lote, guardar detalles, salida y auditoría.
        descontarYRegistrarMovimientos(vendedor, idVenta, numero, plan.tramos());
        auditoria.registrarCambio(AccionAuditoria.CONFIRMAR_VENTA, "VENTA", idVenta,
                "comprobante: " + numero + "; lineas: " + lineas.size() + "; total: " + total
                        + "; pago: " + metodoPago.name());
        return new VentaConfirmadaVista(idVenta, numero);
    }

    private void validarParametrosConfirmacion(MetodoPago metodoPago, UUID claveConfirmacion) {
        if (metodoPago == null) {
            throw new IllegalArgumentException("El método de pago es obligatorio");
        }
        if (claveConfirmacion == null) {
            throw new IllegalArgumentException("La clave de confirmación es obligatoria");
        }
    }

    private VentaConfirmadaVista verificarIdempotenciaPrevia(Usuario vendedor, UUID claveConfirmacion,
            UUID clavePreparacion, Integer idCliente, MetodoPago metodoPago) {
        var ventaExistente = ventaRepositorio.buscarPorClaveConfirmacion(vendedor.idUsuario(), claveConfirmacion);
        if (!claveConfirmacion.equals(clavePreparacion)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La preparación cambió; actualiza el carrito antes de confirmar");
        }
        return ventaExistente.map(v -> devolverVentaExistente(v, idCliente, metodoPago)).orElse(null);
    }

    private void validarLineasYCliente(List<LineaPreparacionVentaVista> lineas, Integer idCliente) {
        if (lineas == null || lineas.isEmpty()) {
            throw new IllegalArgumentException("La venta no tiene productos");
        }
        if (idCliente != null && clienteRepositorio.buscarPorId(idCliente).isEmpty()) {
            throw new IllegalArgumentException("El cliente seleccionado no existe");
        }
    }

    private PlanificacionVenta planificarTramosFefo(List<LineaPreparacionVentaVista> lineas) {
        List<Tramo> tramos = new ArrayList<>();
        BigDecimal subtotal = CERO;
        BigDecimal descuentoTotal = CERO;
        for (var linea : lineas) {
            TotalesLinea totalesLinea = agregarTramosLinea(linea, tramos);
            subtotal = subtotal.add(totalesLinea.bruto());
            descuentoTotal = descuentoTotal.add(totalesLinea.descuento());
        }
        return new PlanificacionVenta(tramos, subtotal, descuentoTotal);
    }

    private TotalesLinea agregarTramosLinea(LineaPreparacionVentaVista linea, List<Tramo> tramos) {
        if (linea == null || linea.cantidad() == null || linea.cantidad() <= 0
                || linea.precioUnitario() == null || linea.precioUnitario().signum() < 0) {
            throw new IllegalArgumentException("La preparación tiene una línea inválida");
        }
        BigDecimal precio = linea.precioUnitario().setScale(2, RoundingMode.HALF_UP);
        BigDecimal bruto = precio.multiply(BigDecimal.valueOf(linea.cantidad()));
        BigDecimal descuentoLinea = linea.descuento().setScale(2, RoundingMode.HALF_UP);
        if (descuentoLinea.signum() < 0 || descuentoLinea.compareTo(bruto) > 0) {
            throw new IllegalArgumentException("El descuento supera el importe de la línea");
        }
        List<AsignacionLoteFefo> asignaciones = planificarSalidaFefo(linea);
        List<BigDecimal> descuentos = RepartoDescuento.repartir(descuentoLinea,
                asignaciones.stream().map(AsignacionLoteFefo::cantidadAsignada).toList());
        for (int i = 0; i < asignaciones.size(); i++) {
            var asignacion = asignaciones.get(i);
            var tramo = new Tramo(asignacion.idLote(), asignacion.cantidadAsignada(), precio, descuentos.get(i));
            if (tramo.descuento().compareTo(tramo.bruto()) > 0) {
                throw new IllegalArgumentException("El descuento no se puede repartir entre los lotes de "
                        + linea.nombre() + "; ajústalo");
            }
            tramos.add(tramo);
        }
        return new TotalesLinea(bruto, descuentoLinea);
    }

    private List<AsignacionLoteFefo> planificarSalidaFefo(LineaPreparacionVentaVista linea) {
        try {
            return lotePrioridadServicio.planificarSalida(linea.idMedicamento(), linea.cantidad());
        } catch (IllegalArgumentException sinStock) {
            throw new StockInsuficienteException(
                    "No hay existencias vigentes suficientes de " + linea.nombre()
                            + "; vuelve a preparar la venta");
        }
    }

    private void descontarYRegistrarMovimientos(Usuario vendedor, Integer idVenta, String numero, List<Tramo> tramos) {
        LocalDate hoy = LocalDate.now(clock);
        tramos.sort(Comparator.comparing(Tramo::idLote));
        for (var tramo : tramos) {
            if (loteRepositorio.descontarStockVigente(tramo.idLote(), tramo.cantidad(), hoy) != 1) {
                throw new StockInsuficienteException("El stock cambió; vuelve a preparar la venta");
            }
        }
        for (var tramo : tramos) {
            ventaRepositorio.insertarDetalle(idVenta, new DetalleVenta(tramo.idLote(), tramo.cantidad(),
                    tramo.precio(), tramo.descuento(), tramo.bruto().subtract(tramo.descuento())));
        }
        Integer idMovimiento = movimientoRepositorio.registrarSalidaPorVenta(
                vendedor.idUsuario(), idVenta, "Venta " + numero);
        for (var tramo : tramos) {
            movimientoRepositorio.registrarDetalle(idMovimiento, tramo.idLote(), tramo.cantidad());
        }
    }

    private record TotalesLinea(BigDecimal bruto, BigDecimal descuento) {
    }

    private record PlanificacionVenta(List<Tramo> tramos, BigDecimal subtotal, BigDecimal descuentoTotal) {
    }

    private VentaConfirmadaVista devolverVentaExistente(VentaRepositorio.VentaIdempotente existente,
            Integer idCliente, MetodoPago metodoPago) {
        if (!java.util.Objects.equals(existente.idCliente(), idCliente)
                || existente.metodoPago() != metodoPago) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "La clave de confirmación ya fue utilizada con otros datos");
        }
        return new VentaConfirmadaVista(existente.idVenta(), existente.numeroComprobante());
    }

    /**
     * Comprobante de una venta. El vendedor solo ve las ventas que registró; el
     * administrador, todas.
     * Vacío si la venta no existe.
     */
    public Optional<ComprobanteVista> obtenerComprobante(Integer idVenta, String nombreUsuario) {
        Usuario usuario = validarVendedor(nombreUsuario);
        var comprobante = ventaRepositorio.buscarComprobante(idVenta);
        if (comprobante.isPresent() && usuario.rol().equals("VENDEDOR")
                && !comprobante.get().idVendedor().equals(usuario.idUsuario())) {
            throw new AccessDeniedException("No puedes ver la venta de otro vendedor");
        }
        return comprobante;
    }

    private Usuario validarVendedor(String nombreUsuario) {
        var usuario = usuarioRepositorio.buscarPorNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
        if (!usuario.activo()
                || !(usuario.rol().equals("ADMINISTRADOR") || usuario.rol().equals("VENDEDOR"))) {
            throw new AccessDeniedException("Usuario no autorizado");
        }
        return usuario;
    }

    /**
     * Consulta el historial general de ventas (solo ADMINISTRADOR).
     * Por defecto consulta los últimos 30 días según el reloj; si hasta &lt; desde se
     * rechaza sin consultar.
     */
    public Historial listarHistorial(String nombreUsuario, FiltroVentasFormulario filtro, int pagina) {
        validarAdministrador(nombreUsuario);
        var efectivo = filtroEfectivo(filtro);
        int total = ventaRepositorio.contar(efectivo);
        int paginas = Math.max(1, (total + VENTAS_POR_PAGINA - 1) / VENTAS_POR_PAGINA);
        int actual = Math.min(Math.max(1, pagina), paginas);
        int offset = (actual - 1) * VENTAS_POR_PAGINA;
        var filas = ventaRepositorio.listar(efectivo, VENTAS_POR_PAGINA, offset);
        BigDecimal totalFiltrado = ventaRepositorio.sumarTotal(efectivo);
        return new Historial(filas, totalFiltrado, total, actual, paginas, efectivo.desde(), efectivo.hasta());
    }

    public Historial listarHistorial(String nombreUsuario, FiltroVentasFormulario filtro) {
        int pagina = (filtro != null && filtro.pagina() != null && filtro.pagina() > 0) ? filtro.pagina() : 1;
        return listarHistorial(nombreUsuario, filtro, pagina);
    }

    public List<Usuario> listarVendedores() {
        return usuarioRepositorio.listarActivos();
    }

    /**
     * Consulta las ventas propias del vendedor autenticado.
     * Rango máximo de 30 días, por defecto hoy según Clock.
     */
    public MisVentas listarMisVentas(String nombreUsuario, LocalDate desde, LocalDate hasta) {
        return listarMisVentas(nombreUsuario, desde, hasta, 1);
    }

    public MisVentas listarMisVentas(String nombreUsuario, LocalDate desde, LocalDate hasta, int pagina) {
        var usuario = validarSoloVendedor(nombreUsuario);
        LocalDate hoy = LocalDate.now(clock);

        LocalDate desdeEfectivo = desde;
        LocalDate hastaEfectivo = hasta;

        if (desdeEfectivo == null && hastaEfectivo == null) {
            desdeEfectivo = hoy;
            hastaEfectivo = hoy;
        } else if (desdeEfectivo == null) {
            desdeEfectivo = hastaEfectivo;
        } else if (hastaEfectivo == null) {
            hastaEfectivo = hoy;
        }

        if (hastaEfectivo.isBefore(desdeEfectivo)) {
            throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial");
        }

        if (desdeEfectivo.isBefore(hoy.minusDays(30))
                || java.time.temporal.ChronoUnit.DAYS.between(desdeEfectivo, hastaEfectivo) > 30) {
            throw new IllegalArgumentException("El rango de fechas no puede superar los 30 días hacia atrás");
        }

        var filtro = new FiltroVentasFormulario(desdeEfectivo, hastaEfectivo, usuario.idUsuario(), null, null);
        int total = ventaRepositorio.contar(filtro);
        int paginas = Math.max(1, (total + VENTAS_POR_PAGINA - 1) / VENTAS_POR_PAGINA);
        int actual = Math.min(Math.max(1, pagina), paginas);
        int offset = (actual - 1) * VENTAS_POR_PAGINA;
        var filas = ventaRepositorio.listar(filtro, VENTAS_POR_PAGINA, offset);
        return new MisVentas(filas, desdeEfectivo, hastaEfectivo, total, actual, paginas);
    }

    private Usuario validarSoloVendedor(String nombreUsuario) {
        var usuario = usuarioRepositorio.buscarPorNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
        if (!usuario.activo() || !usuario.rol().equals("VENDEDOR")) {
            throw new AccessDeniedException("Usuario no autorizado");
        }
        return usuario;
    }

    private FiltroVentasFormulario filtroEfectivo(FiltroVentasFormulario filtro) {
        LocalDate hoy = LocalDate.now(clock);
        LocalDate desde = filtro != null ? filtro.desde() : null;
        LocalDate hasta = filtro != null ? filtro.hasta() : null;

        if (desde == null && hasta == null) {
            hasta = hoy;
            desde = hoy.minusDays(30);
        } else if (desde == null) {
            desde = hasta.minusDays(30);
        } else if (hasta == null) {
            hasta = hoy;
        }

        if (hasta.isBefore(desde)) {
            throw new IllegalArgumentException("La fecha final no puede ser anterior a la inicial");
        }

        Integer idVendedor = filtro != null ? filtro.idVendedor() : null;
        String comprobante = filtro != null ? filtro.comprobante() : null;
        com.farmacia.model.MetodoPago metodoPago = filtro != null ? filtro.metodoPago() : null;
        Integer pagina = filtro != null ? filtro.pagina() : null;

        return new FiltroVentasFormulario(desde, hasta, idVendedor, comprobante, metodoPago, pagina);
    }

    private Usuario validarAdministrador(String nombreUsuario) {
        var usuario = usuarioRepositorio.buscarPorNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
        if (!usuario.activo() || !usuario.rol().equals("ADMINISTRADOR")) {
            throw new AccessDeniedException("Usuario no autorizado");
        }
        return usuario;
    }

    private record Tramo(Integer idLote, Integer cantidad, BigDecimal precio, BigDecimal descuento) {
        BigDecimal bruto() {
            return precio.multiply(BigDecimal.valueOf(cantidad));
        }
    }
}
