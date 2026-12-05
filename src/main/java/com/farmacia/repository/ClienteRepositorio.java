package com.farmacia.repository;

import com.farmacia.dto.ClienteFormulario;
import com.farmacia.exception.ClienteConVentasException;
import com.farmacia.model.Cliente;
import com.farmacia.model.ClienteResumenVista;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ClienteRepositorio {
    public static final String MENSAJE_CLIENTE_CON_VENTAS =
            "No se puede eliminar el cliente porque tiene ventas registradas";

    private final JdbcTemplate jdbcTemplate;

    public ClienteRepositorio(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<ClienteResumenVista> listar(String texto) {
        String sql = """
                SELECT c.id_cliente, c.tipo_documento, c.numero_documento, c.nombre_completo, c.telefono, c.correo,
                       COUNT(v.id_venta) AS compras
                FROM cliente c
                LEFT JOIN venta v ON v.id_cliente = c.id_cliente
                WHERE POSITION(LOWER(?) IN LOWER(c.nombre_completo)) > 0
                   OR POSITION(LOWER(?) IN LOWER(c.numero_documento)) > 0
                GROUP BY c.id_cliente, c.tipo_documento, c.numero_documento, c.nombre_completo, c.telefono, c.correo
                ORDER BY c.nombre_completo, c.id_cliente
                """;
        return jdbcTemplate.query(sql, (fila, numeroFila) -> new ClienteResumenVista(fila.getInt("id_cliente"),
                fila.getString("tipo_documento"), fila.getString("numero_documento"),
                fila.getString("nombre_completo"), fila.getString("telefono"), fila.getString("correo"),
                fila.getLong("compras")),
                texto, texto);
    }

    public List<ClienteResumenVista> listar(String texto, int limite) {
        String filtro = texto == null ? "" : texto.strip();
        int tope = Math.clamp(limite, 1, 50);
        String sql = """
                SELECT c.id_cliente, c.tipo_documento, c.numero_documento, c.nombre_completo, c.telefono, c.correo,
                       COUNT(v.id_venta) AS compras
                FROM cliente c
                LEFT JOIN venta v ON v.id_cliente = c.id_cliente
                WHERE ? = ''
                   OR POSITION(LOWER(?) IN LOWER(c.nombre_completo)) > 0
                   OR POSITION(LOWER(?) IN LOWER(c.numero_documento)) > 0
                GROUP BY c.id_cliente, c.tipo_documento, c.numero_documento, c.nombre_completo, c.telefono, c.correo
                ORDER BY c.nombre_completo, c.id_cliente
                LIMIT ?
                """;
        return jdbcTemplate.query(sql, (fila, numeroFila) -> new ClienteResumenVista(fila.getInt("id_cliente"),
                fila.getString("tipo_documento"), fila.getString("numero_documento"),
                fila.getString("nombre_completo"), fila.getString("telefono"), fila.getString("correo"),
                fila.getLong("compras")),
                filtro, filtro, filtro, tope);
    }

    public Optional<Cliente> buscarPorId(Integer id) {
        String sql = """
                SELECT id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo
                FROM cliente WHERE id_cliente = ?
                """;
        return jdbcTemplate.query(sql, (fila, numeroFila) -> mapear(fila.getInt("id_cliente"),
                fila.getString("tipo_documento"), fila.getString("numero_documento"),
                fila.getString("nombre_completo"), fila.getString("telefono"), fila.getString("correo")), id)
                .stream().findFirst();
    }

    public Optional<Cliente> buscarPorDocumento(String tipoDocumento, String numeroDocumento) {
        String sql = """
                SELECT id_cliente, tipo_documento, numero_documento, nombre_completo, telefono, correo
                FROM cliente WHERE tipo_documento = ? AND numero_documento = ?
                """;
        return jdbcTemplate.query(sql, (fila, numeroFila) -> mapear(fila.getInt("id_cliente"),
                fila.getString("tipo_documento"), fila.getString("numero_documento"),
                fila.getString("nombre_completo"), fila.getString("telefono"), fila.getString("correo")),
                tipoDocumento, numeroDocumento).stream().findFirst();
    }

    public boolean existeDocumento(String tipoDocumento, String numeroDocumento, Integer idExcluir) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1 FROM cliente
                    WHERE tipo_documento = ? AND numero_documento = ?
                      AND (CAST(? AS INTEGER) IS NULL OR id_cliente <> ?)
                )
                """;
        Boolean existe = jdbcTemplate.queryForObject(sql, Boolean.class,
                tipoDocumento, numeroDocumento, idExcluir, idExcluir);
        return Boolean.TRUE.equals(existe);
    }

    public Integer guardar(ClienteFormulario formulario) {
        String sql = """
                INSERT INTO cliente(tipo_documento, numero_documento, nombre_completo, telefono, correo)
                VALUES (?, ?, ?, ?, ?) RETURNING id_cliente
                """;
        return jdbcTemplate.queryForObject(sql, Integer.class, formulario.tipoDocumento(),
                formulario.numeroDocumento(), formulario.nombreCompleto(), formulario.telefono(), formulario.correo());
    }

    public int actualizar(Integer id, ClienteFormulario formulario) {
        String sql = """
                UPDATE cliente
                SET tipo_documento = ?, numero_documento = ?, nombre_completo = ?, telefono = ?, correo = ?
                WHERE id_cliente = ?
                """;
        return jdbcTemplate.update(sql, formulario.tipoDocumento(), formulario.numeroDocumento(),
                formulario.nombreCompleto(), formulario.telefono(), formulario.correo(), id);
    }

    public boolean tieneVentas(Integer id) {
        if (id == null) {
            return false;
        }
        Boolean existe = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM venta WHERE id_cliente = ?)",
                Boolean.class, id);
        return Boolean.TRUE.equals(existe);
    }

    public int eliminar(Integer id) {
        if (id == null) {
            return 0;
        }
        if (tieneVentas(id)) {
            throw new ClienteConVentasException(MENSAJE_CLIENTE_CON_VENTAS);
        }
        try {
            return jdbcTemplate.update("DELETE FROM cliente WHERE id_cliente = ?", id);
        } catch (DataAccessException ex) {
            if (esErrorClienteConVentas(ex)) {
                throw new ClienteConVentasException(MENSAJE_CLIENTE_CON_VENTAS, ex);
            }
            throw ex;
        }
    }

    private static boolean esErrorClienteConVentas(DataAccessException ex) {
        for (Throwable causa = ex; causa != null; causa = causa.getCause()) {
            String msg = causa.getMessage() == null ? "" : causa.getMessage().toLowerCase(Locale.ROOT);
            if (causa instanceof SQLException sqlEx && "P0001".equals(sqlEx.getSQLState())
                    && msg.contains("ventas")) {
                return true;
            }
            if (msg.contains("tiene ventas registradas") || msg.contains("tiene ventas asociadas")) {
                return true;
            }
        }
        return false;
    }

    public Optional<String> buscarTitularPorCorreo(String correo, Integer idExcluir) {
        if (correo == null || correo.isBlank()) {
            return Optional.empty();
        }
        String sql = """
                SELECT nombre_completo
                FROM cliente
                WHERE correo = ? AND (CAST(? AS INTEGER) IS NULL OR id_cliente <> ?)
                LIMIT 1
                """;
        List<String> resultados = jdbcTemplate.query(
                sql, (rs, rowNum) -> rs.getString("nombre_completo"), correo, idExcluir, idExcluir);
        return resultados.isEmpty() ? Optional.empty() : Optional.of(resultados.get(0));
    }

    public Optional<String> buscarTitularPorTelefono(String telefono, Integer idExcluir) {
        if (telefono == null || telefono.isBlank()) {
            return Optional.empty();
        }
        String sql = """
                SELECT nombre_completo
                FROM cliente
                WHERE telefono = ? AND (CAST(? AS INTEGER) IS NULL OR id_cliente <> ?)
                LIMIT 1
                """;
        List<String> resultados = jdbcTemplate.query(
                sql, (rs, rowNum) -> rs.getString("nombre_completo"), telefono, idExcluir, idExcluir);
        return resultados.isEmpty() ? Optional.empty() : Optional.of(resultados.get(0));
    }

    private Cliente mapear(Integer id, String tipo, String numero, String nombre, String telefono, String correo) {
        return new Cliente(id, tipo, numero, nombre, telefono, correo);
    }
}
