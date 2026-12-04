package com.farmacia.repository;

import com.farmacia.model.ClienteFragmentoFila;
import com.farmacia.model.UsuarioCredencialFila;
import com.farmacia.model.UsuarioPublicoFila;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Lectura directa de los fragmentos físicos de BD II (cliente_dni, cliente_ruc,
 * usuario_publico, usuario_credencial) y verificaciones de integridad sobre
 * ellos.
 */
@Repository
public class FragmentacionRepositorio {

    private static final RowMapper<ClienteFragmentoFila> MAPEO_CLIENTE_FRAGMENTO = (fila,
            numero) -> new ClienteFragmentoFila(
                    fila.getInt("id_cliente"),
                    fila.getString("numero_documento"),
                    fila.getString("nombre_completo"),
                    fila.getString("telefono"),
                    fila.getString("correo"));

    private static final RowMapper<UsuarioPublicoFila> MAPEO_USUARIO_PUBLICO = (fila, numero) -> new UsuarioPublicoFila(
            fila.getInt("id_usuario"),
            fila.getString("nombre"),
            fila.getString("nombre_usuario"),
            fila.getString("rol"),
            fila.getBoolean("activo"),
            fila.getObject("ultimo_acceso", LocalDateTime.class));

    private static final RowMapper<UsuarioCredencialFila> MAPEO_USUARIO_CREDENCIAL = (fila,
            numero) -> new UsuarioCredencialFila(
                    fila.getInt("id_usuario"));

    private final JdbcTemplate jdbcTemplate;

    public FragmentacionRepositorio(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long contarClientesDni() {
        return consultarConteo("SELECT COUNT(*) FROM cliente_dni");
    }

    public long contarClientesRuc() {
        return consultarConteo("SELECT COUNT(*) FROM cliente_ruc");
    }

    public long contarUsuariosPublicos() {
        return consultarConteo("SELECT COUNT(*) FROM usuario_publico");
    }

    public long contarUsuariosCredenciales() {
        return consultarConteo("SELECT COUNT(*) FROM usuario_credencial");
    }

    public List<ClienteFragmentoFila> listarMuestraClientesDni() {
        String sql = """
                SELECT id_cliente, numero_documento, nombre_completo, telefono, correo
                FROM cliente_dni
                ORDER BY id_cliente ASC
                LIMIT 50
                """;
        return jdbcTemplate.query(sql, MAPEO_CLIENTE_FRAGMENTO);
    }

    public List<ClienteFragmentoFila> listarMuestraClientesRuc() {
        String sql = """
                SELECT id_cliente, numero_documento, nombre_completo, telefono, correo
                FROM cliente_ruc
                ORDER BY id_cliente ASC
                LIMIT 50
                """;
        return jdbcTemplate.query(sql, MAPEO_CLIENTE_FRAGMENTO);
    }

    public List<UsuarioPublicoFila> listarMuestraUsuariosPublicos() {
        String sql = """
                SELECT id_usuario, nombre, nombre_usuario, rol, activo, ultimo_acceso
                FROM usuario_publico
                ORDER BY id_usuario ASC
                LIMIT 50
                """;
        return jdbcTemplate.query(sql, MAPEO_USUARIO_PUBLICO);
    }

    public List<UsuarioCredencialFila> listarMuestraUsuariosCredenciales() {
        String sql = """
                SELECT id_usuario
                FROM usuario_credencial
                ORDER BY id_usuario ASC
                LIMIT 50
                """;
        return jdbcTemplate.query(sql, MAPEO_USUARIO_CREDENCIAL);
    }

    /** H1: IDs repetidos entre cliente_dni y cliente_ruc. */
    public long verificarH1IdsRepetidosCliente() {
        String sql = """
                SELECT COUNT(*)
                FROM cliente_dni d
                JOIN cliente_ruc r ON r.id_cliente = d.id_cliente
                """;
        return consultarConteo(sql);
    }

    /**
     * H2: filas fuera de su criterio de fragmentación en cliente_dni o cliente_ruc.
     */
    public long verificarH2FilasFueraDeCriterioCliente() {
        String sql = """
                SELECT (SELECT COUNT(*) FROM cliente_dni WHERE tipo_documento <> 'DNI')
                     + (SELECT COUNT(*) FROM cliente_ruc WHERE tipo_documento <> 'RUC')
                """;
        return consultarConteo(sql);
    }

    /**
     * H3: |COUNT(*) de la vista cliente - (filas de cliente_dni + filas de
     * cliente_ruc)|.
     */
    public long verificarH3CompletitudHorizontalCliente() {
        String sql = """
                SELECT ABS(
                    (SELECT COUNT(*) FROM cliente)
                    - ((SELECT COUNT(*) FROM cliente_dni) + (SELECT COUNT(*) FROM cliente_ruc))
                )
                """;
        return consultarConteo(sql);
    }

    /** V1: usuario_publico sin credencial más credenciales sin usuario_publico. */
    public long verificarV1HuerfanosUsuario() {
        String sql = """
                SELECT (SELECT COUNT(*) FROM usuario_publico p
                        WHERE NOT EXISTS (SELECT 1 FROM usuario_credencial c WHERE c.id_usuario = p.id_usuario))
                     + (SELECT COUNT(*) FROM usuario_credencial c
                        WHERE NOT EXISTS (SELECT 1 FROM usuario_publico p WHERE p.id_usuario = c.id_usuario))
                """;
        return consultarConteo(sql);
    }

    /** V2: |COUNT(*) de la vista usuario - COUNT(*) de usuario_publico|. */
    public long verificarV2ReconstruccionVerticalUsuario() {
        String sql = """
                SELECT ABS(
                    (SELECT COUNT(*) FROM usuario)
                    - (SELECT COUNT(*) FROM usuario_publico)
                )
                """;
        return consultarConteo(sql);
    }

    private long consultarConteo(String sql) {
        Long total = jdbcTemplate.queryForObject(sql, Long.class);
        return total == null ? 0L : total;
    }
}
