package com.farmacia.repository;

import com.farmacia.dto.FiltroVentasFormulario;
import com.farmacia.model.ComprobanteVista;
import com.farmacia.model.DetalleVenta;
import com.farmacia.model.MetodoPago;
import com.farmacia.model.VentaResumenVista;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class VentaRepositorio {
    public record VentaIdempotente(
            Integer idVenta,
            String numeroComprobante,
            Integer idCliente,
            MetodoPago metodoPago) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public VentaRepositorio(JdbcTemplate jdbcTemplate, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
    }

    /**
     * Siguiente correlativo atómico de la secuencia: B001-00000001, B001-00000002,
     * ...
     */
    public String siguienteNumeroComprobante() {
        return jdbcTemplate.queryForObject(
                "SELECT 'B001-' || lpad(nextval('seq_numero_comprobante')::text, 8, '0')",
                String.class);
    }

    public Integer insertar(Integer idUsuario, Integer idCliente, BigDecimal subtotal,
            BigDecimal descuentoTotal, BigDecimal total, String numeroComprobante, MetodoPago metodoPago) {
        String sql = """
                INSERT INTO venta (id_usuario, id_cliente, fecha_hora, subtotal, descuento_total, total,
                                   numero_comprobante, metodo_pago)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                RETURNING id_venta
                """;
        return jdbcTemplate.queryForObject(sql, Integer.class,
                idUsuario, idCliente, LocalDateTime.now(clock), subtotal, descuentoTotal, total, numeroComprobante,
                metodoPago != null ? metodoPago.name() : null);
    }

    public Optional<Integer> insertarIdempotente(Integer idUsuario, Integer idCliente, BigDecimal subtotal,
            BigDecimal descuentoTotal, BigDecimal total, String numeroComprobante, MetodoPago metodoPago,
            UUID claveConfirmacion) {
        String sql = """
                INSERT INTO venta (id_usuario, id_cliente, fecha_hora, subtotal, descuento_total, total,
                                   numero_comprobante, metodo_pago, clave_confirmacion)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id_usuario, clave_confirmacion) WHERE clave_confirmacion IS NOT NULL DO NOTHING
                RETURNING id_venta
                """;
        return jdbcTemplate.query(sql, (fila, numero) -> fila.getInt("id_venta"),
                idUsuario, idCliente, LocalDateTime.now(clock), subtotal, descuentoTotal, total, numeroComprobante,
                metodoPago.name(), claveConfirmacion).stream().findFirst();
    }

    public Optional<VentaIdempotente> buscarPorClaveConfirmacion(Integer idUsuario, UUID claveConfirmacion) {
        String sql = """
                SELECT id_venta, numero_comprobante, id_cliente, metodo_pago
                FROM venta
                WHERE id_usuario = ? AND clave_confirmacion = ?
                """;
        return jdbcTemplate.query(sql, (fila, numero) -> new VentaIdempotente(
                fila.getInt("id_venta"),
                fila.getString("numero_comprobante"),
                fila.getObject("id_cliente", Integer.class),
                parsearMetodoPago(fila.getString("metodo_pago"))),
                idUsuario, claveConfirmacion).stream().findFirst();
    }

    public Integer insertar(Integer idUsuario, Integer idCliente, BigDecimal subtotal,
            BigDecimal descuentoTotal, BigDecimal total, String numeroComprobante) {
        return insertar(idUsuario, idCliente, subtotal, descuentoTotal, total, numeroComprobante, null);
    }

    public void insertarDetalle(Integer idVenta, DetalleVenta detalle) {
        String sql = """
                INSERT INTO detalle_venta (id_venta, id_lote, cantidad, precio_unitario, descuento_importe, importe)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        jdbcTemplate.update(sql, idVenta, detalle.idLote(), detalle.cantidad(),
                detalle.precioUnitario(), detalle.descuentoImporte(), detalle.importe());
    }

    public Optional<ComprobanteVista> buscarComprobante(Integer idVenta) {
        String sqlLineas = """
                SELECT m.codigo, m.nombre, l.numero_lote, l.fecha_vencimiento, d.cantidad,
                       d.precio_unitario, d.descuento_importe, d.importe
                FROM detalle_venta d
                JOIN lote l ON l.id_lote = d.id_lote
                JOIN medicamento m ON m.id_medicamento = l.id_medicamento
                WHERE d.id_venta = ?
                ORDER BY d.id_detalle_venta
                """;
        List<ComprobanteVista.Linea> lineas = jdbcTemplate.query(sqlLineas,
                (fila, numero) -> new ComprobanteVista.Linea(
                        fila.getString("codigo"),
                        fila.getString("nombre"),
                        fila.getString("numero_lote"),
                        fila.getObject("fecha_vencimiento", LocalDate.class),
                        fila.getInt("cantidad"),
                        fila.getBigDecimal("precio_unitario"),
                        fila.getBigDecimal("descuento_importe"),
                        fila.getBigDecimal("importe")),
                idVenta);

        String sqlCabecera = """
                SELECT v.id_venta, v.numero_comprobante, v.fecha_hora, v.id_usuario,
                       u.nombre AS vendedor, c.nombre_completo AS cliente,
                       CASE WHEN c.id_cliente IS NULL THEN NULL
                            ELSE c.tipo_documento || ' ' || c.numero_documento END AS documento_cliente,
                       v.subtotal, v.descuento_total, v.total, v.metodo_pago
                FROM venta v
                JOIN usuario u ON u.id_usuario = v.id_usuario
                LEFT JOIN cliente c ON c.id_cliente = v.id_cliente
                WHERE v.id_venta = ?
                """;
        return jdbcTemplate.query(sqlCabecera,
                (fila, numero) -> new ComprobanteVista(
                        fila.getInt("id_venta"),
                        fila.getString("numero_comprobante"),
                        fila.getObject("fecha_hora", LocalDateTime.class),
                        fila.getInt("id_usuario"),
                        fila.getString("vendedor"),
                        fila.getString("cliente"),
                        fila.getString("documento_cliente"),
                        lineas,
                        fila.getBigDecimal("subtotal"),
                        fila.getBigDecimal("descuento_total"),
                        fila.getBigDecimal("total"),
                        parsearMetodoPago(fila.getString("metodo_pago"))),
                idVenta).stream().findFirst();
    }

    private static final RowMapper<VentaResumenVista> MAPEO_RESUMEN = (fila, numero) -> new VentaResumenVista(
            fila.getInt("id_venta"),
            fila.getString("numero_comprobante"),
            fila.getObject("fecha_hora", LocalDateTime.class),
            fila.getInt("id_usuario"),
            fila.getString("vendedor"),
            fila.getString("cliente"),
            fila.getBigDecimal("subtotal"),
            fila.getBigDecimal("descuento_total"),
            fila.getBigDecimal("total"),
            parsearMetodoPago(fila.getString("metodo_pago")));

    /**
     * Lista ventas paginadas con filtros opcionales (spec 005, CA-1.1, 1.2, 1.3,
     * 1.6).
     */
    @SuppressWarnings("java:S2077") // Consulta con clausulas SQL constantes y parametros posicionales '?' seguros
                                    // contra SQLi
    public List<VentaResumenVista> listar(FiltroVentasFormulario filtro, int limite, int offset) {
        List<Object> parametros = new ArrayList<>();
        String sql = """
                SELECT v.id_venta, v.numero_comprobante, v.fecha_hora, v.id_usuario,
                       u.nombre AS vendedor, c.nombre_completo AS cliente,
                       v.subtotal, v.descuento_total, v.total, v.metodo_pago
                FROM venta v
                JOIN usuario u ON u.id_usuario = v.id_usuario
                LEFT JOIN cliente c ON c.id_cliente = v.id_cliente
                """ + condiciones(filtro, parametros) + """
                 ORDER BY v.fecha_hora DESC, v.id_venta DESC
                 LIMIT ? OFFSET ?
                """;
        parametros.add(limite);
        parametros.add(offset);
        return jdbcTemplate.query(sql, MAPEO_RESUMEN, parametros.toArray());
    }

    /**
     * Cuenta el total de ventas que cumplen el filtro (spec 005, CA-1.6).
     */
    @SuppressWarnings("java:S2077") // Consulta con clausulas SQL constantes y parametros posicionales '?' seguros
                                    // contra SQLi
    public int contar(FiltroVentasFormulario filtro) {
        List<Object> parametros = new ArrayList<>();
        String sql = "SELECT COUNT(*) FROM venta v" + condiciones(filtro, parametros);
        Integer total = jdbcTemplate.queryForObject(sql, Integer.class, parametros.toArray());
        return total == null ? 0 : total;
    }

    /**
     * Calcula la suma acumulada de total de todas las ventas del filtro (spec 005,
     * CA-1.5).
     */
    @SuppressWarnings("java:S2077") // Consulta con clausulas SQL constantes y parametros posicionales '?' seguros
                                    // contra SQLi
    public BigDecimal sumarTotal(FiltroVentasFormulario filtro) {
        List<Object> parametros = new ArrayList<>();
        String sql = "SELECT COALESCE(SUM(v.total), 0) FROM venta v" + condiciones(filtro, parametros);
        BigDecimal total = jdbcTemplate.queryForObject(sql, BigDecimal.class, parametros.toArray());
        return total == null ? BigDecimal.ZERO : total;
    }

    private static String condiciones(FiltroVentasFormulario filtro, List<Object> parametros) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        if (filtro != null) {
            if (filtro.desde() != null) {
                where.append(" AND v.fecha_hora >= ?");
                parametros.add(filtro.desde().atStartOfDay());
            }
            if (filtro.hasta() != null) {
                where.append(" AND v.fecha_hora < ?");
                parametros.add(filtro.hasta().plusDays(1).atStartOfDay());
            }
            if (filtro.idVendedor() != null) {
                where.append(" AND v.id_usuario = ?");
                parametros.add(filtro.idVendedor());
            }
            if (tieneTexto(filtro.comprobante())) {
                where.append(" AND v.numero_comprobante ILIKE ?");
                parametros.add(filtro.comprobante().strip() + "%");
            }
            if (filtro.metodoPago() != null) {
                where.append(" AND v.metodo_pago = ?");
                parametros.add(filtro.metodoPago().name());
            }
        }
        return where.toString();
    }

    private static boolean tieneTexto(String valor) {
        return valor != null && !valor.isBlank();
    }

    private static MetodoPago parsearMetodoPago(String valor) {
        return tieneTexto(valor) ? MetodoPago.valueOf(valor) : null;
    }
}