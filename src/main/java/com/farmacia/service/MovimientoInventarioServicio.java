package com.farmacia.service;

import com.farmacia.dto.ExistenciaInicialFormulario;
import com.farmacia.dto.FiltroMovimientosFormulario;
import com.farmacia.dto.SalidaInventarioFormulario;
import com.farmacia.model.DetalleMovimientoInventario;
import com.farmacia.model.MovimientoInventario;
import com.farmacia.model.Usuario;
import com.farmacia.repository.LoteRepositorio;
import com.farmacia.repository.MedicamentoRepositorio;
import com.farmacia.repository.MovimientoInventarioRepositorio;
import com.farmacia.repository.UsuarioRepositorio;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class MovimientoInventarioServicio {

        public static final int MOVIMIENTOS_POR_PAGINA = 25;

        private record ReclamacionOperacion(Integer idMovimiento, boolean nueva) {}

        public record Kardex(
                List<MovimientoInventario> filas,
                int total,
                int pagina,
                int paginas) {}

        private final MovimientoInventarioRepositorio repositorio;
        private final LoteRepositorio loteRepositorio;
        private final UsuarioRepositorio usuarioRepositorio;
        private final MedicamentoRepositorio medicamentoRepositorio;
        private final Clock clock;
        private final AuditoriaServicio auditoria;

        public MovimientoInventarioServicio(
                        MovimientoInventarioRepositorio repositorio,
                        LoteRepositorio loteRepositorio,
                        UsuarioRepositorio usuarioRepositorio,
                        MedicamentoRepositorio medicamentoRepositorio,
                        Clock clock,
                        AuditoriaServicio auditoria) {

                this.repositorio = repositorio;
                this.loteRepositorio = loteRepositorio;
                this.usuarioRepositorio = usuarioRepositorio;
                this.medicamentoRepositorio = Objects.requireNonNull(medicamentoRepositorio, "medicamentoRepositorio");
                this.clock = clock != null ? clock : Clock.system(com.farmacia.util.FormatoUltimoAcceso.ZONA_LIMA);
                this.auditoria = auditoria;
        }

        public List<MovimientoInventario> listar() {
                return repositorio.listar();
        }

        public List<MovimientoInventario> listar(FiltroMovimientosFormulario filtro) {
                return repositorio.listar(filtro);
        }

        public Kardex listarKardex(FiltroMovimientosFormulario filtro, int pagina) {
                if (filtro != null && filtro.desde() != null && filtro.hasta() != null
                                && filtro.hasta().isBefore(filtro.desde())) {
                        throw new IllegalArgumentException("La fecha final no puede ser anterior a la fecha inicial");
                }
                int total = repositorio.contar(filtro);
                int paginas = Math.max(1, (total + MOVIMIENTOS_POR_PAGINA - 1) / MOVIMIENTOS_POR_PAGINA);
                int actual = Math.min(Math.max(1, pagina), paginas);
                int offset = (actual - 1) * MOVIMIENTOS_POR_PAGINA;
                List<MovimientoInventario> filas = repositorio.listar(filtro, MOVIMIENTOS_POR_PAGINA, offset);
                return new Kardex(filas, total, actual, paginas);
        }

        public List<Usuario> listarUsuariosActivos() {
                return usuarioRepositorio.listarActivos();
        }

        public List<DetalleMovimientoInventario> listarDetalles(Integer idMovimiento) {
                return repositorio.listarDetalles(idMovimiento);
        }

        public Optional<MovimientoInventario> buscarPorId(Integer idMovimiento) {
                return repositorio.buscarPorId(idMovimiento);
        }

        /**
         * Resuelve el enlace de auditoría hacia la entidad de origen (venta u orden de compra)
         * basándose en datos estructurados y validando los permisos del usuario autenticado (Ajuste 023).
         */
        public String resolverEnlaceOrigen(MovimientoInventario movimiento, Authentication authentication) {
                if (movimiento == null || authentication == null) {
                        return null;
                }
                boolean puedeVerVentas = authentication.getAuthorities().stream()
                                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMINISTRADOR") || a.getAuthority().equals("ROLE_VENDEDOR"));
                boolean puedeVerOrdenes = authentication.getAuthorities().stream()
                                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMINISTRADOR") || a.getAuthority().equals("ROLE_COMPRAS") || a.getAuthority().equals("ROLE_ALMACENERO"));

                if (movimiento.idVenta() != null && puedeVerVentas) {
                        return "/ventas/" + movimiento.idVenta();
                }
                if (movimiento.idOrden() != null && puedeVerOrdenes) {
                        return "/ordenes-compra/" + movimiento.idOrden();
                }
                return null;
        }

        @Transactional(rollbackFor = Exception.class)
        public Integer registrarExistenciaInicial(String nombreUsuario, ExistenciaInicialFormulario formulario) {
                if (formulario == null) {
                        throw new IllegalArgumentException("El formulario es obligatorio");
                }
                if (formulario.claveOperacion() == null) {
                        throw new IllegalArgumentException("La clave de la operación es obligatoria");
                }
                if (formulario.idMedicamento() == null) {
                        throw new IllegalArgumentException("Selecciona un medicamento");
                }
                if (formulario.numeroLote() == null || formulario.numeroLote().isBlank()
                                || formulario.numeroLote().strip().length() > 50) {
                        throw new IllegalArgumentException("El número de lote es obligatorio y no puede superar los 50 caracteres");
                }
                if (formulario.fechaVencimiento() == null) {
                        throw new IllegalArgumentException("La fecha de vencimiento es obligatoria");
                }
                if (formulario.cantidad() == null || formulario.cantidad() <= 0) {
                        throw new IllegalArgumentException("La cantidad debe ser mayor que cero");
                }
                if (formulario.motivo() == null || formulario.motivo().isBlank()
                                || formulario.motivo().strip().length() > 250) {
                        throw new IllegalArgumentException("El motivo es obligatorio y no puede superar los 250 caracteres");
                }

                Usuario usuario = usuarioRepositorio.buscarPorNombreUsuario(nombreUsuario)
                                .orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
                if (!usuario.activo()
                                || !(usuario.rol().equals("ADMINISTRADOR")
                                                || usuario.rol().equals("ALMACENERO"))) {
                        throw new AccessDeniedException("Usuario no autorizado");
                }

                String numeroLote = formulario.numeroLote().strip();
                String motivo = formulario.motivo().strip();
                String huella = HuellaOperacionInventario.calcular(
                                "EXISTENCIA_INICIAL",
                                usuario.idUsuario(),
                                null,
                                motivo,
                                List.of(
                                                formulario.idMedicamento().toString(),
                                                numeroLote,
                                                formulario.fechaVencimiento().toString(),
                                                formulario.cantidad().toString(),
                                                Boolean.toString(Boolean.TRUE.equals(formulario.confirmarAcumulacion()))));
                ReclamacionOperacion operacion = reclamarOperacionIdempotente(
                                usuario.idUsuario(),
                                null,
                                "ENTRADA",
                                motivo,
                                formulario.claveOperacion(),
                                huella);
                if (!operacion.nueva()) {
                        return operacion.idMovimiento();
                }

                if (!formulario.fechaVencimiento().isAfter(LocalDate.now(clock))) {
                        throw new IllegalArgumentException("La fecha de vencimiento debe ser posterior a hoy");
                }

                var med = medicamentoRepositorio.buscarPorId(formulario.idMedicamento())
                                .orElseThrow(() -> new IllegalArgumentException("El medicamento seleccionado no existe"));
                if (!med.activo()) {
                        throw new IllegalArgumentException("No se pueden registrar existencias de un medicamento inactivo");
                }

                var loteExistenteOpt = loteRepositorio.buscarPorMedicamentoYNumero(formulario.idMedicamento(), numeroLote);
                if (loteExistenteOpt.isPresent()) {
                        var loteExistente = loteExistenteOpt.get();
                        if (!loteExistente.fechaVencimiento().equals(formulario.fechaVencimiento())) {
                                throw new IllegalArgumentException("El número de lote ya existe con otra fecha de vencimiento");
                        }
                        if (!Boolean.TRUE.equals(formulario.confirmarAcumulacion())) {
                                throw new IllegalArgumentException("Ese lote ya existe con la misma fecha de vencimiento. Marca «Sumar a un lote que ya existe» para añadir la cantidad.");
                        }
                }

                Integer idLote = loteRepositorio.registrarOIncrementar(
                                formulario.idMedicamento(),
                                numeroLote,
                                formulario.fechaVencimiento(),
                                formulario.cantidad());

                repositorio.registrarDetalle(operacion.idMovimiento(), idLote, formulario.cantidad());

                auditoria.registrarCambio(AccionAuditoria.EXISTENCIA_INICIAL, "LOTE", idLote,
                                "movimiento: " + operacion.idMovimiento() + "; cantidad: " + formulario.cantidad() + "; motivo: " + motivo);
                return operacion.idMovimiento();
        }

        @Transactional
        public Integer registrarSalida(
                        Integer idLote,
                        String nombreUsuario,
                        SalidaInventarioFormulario formulario) {

                if (formulario == null) {
                        throw new IllegalArgumentException("El formulario es obligatorio");
                }
                if (formulario.claveOperacion() == null) {
                        throw new IllegalArgumentException("La clave de la operación es obligatoria");
                }
                if (idLote == null) {
                        throw new IllegalArgumentException("El lote es obligatorio");
                }
                if (formulario.cantidad() == null || formulario.cantidad() <= 0) {
                        throw new IllegalArgumentException(
                                        "La cantidad debe ser mayor que cero");
                }

                if (formulario.motivo() == null || formulario.motivo().isBlank()
                                || formulario.motivo().length() > 250) {
                        throw new IllegalArgumentException(
                                        "El motivo es obligatorio y admite hasta 250 caracteres");
                }

                Usuario usuario = usuarioRepositorio
                                .buscarPorNombreUsuario(nombreUsuario)
                                .orElseThrow(() -> new AccessDeniedException(
                                                "Usuario no autorizado"));

                if (!usuario.activo()
                                || !(usuario.rol().equals("ADMINISTRADOR")
                                                || usuario.rol().equals("ALMACENERO"))) {
                        throw new AccessDeniedException("Usuario no autorizado");
                }

                String motivo = formulario.motivo().strip();
                String huella = HuellaOperacionInventario.calcular(
                                "SALIDA",
                                usuario.idUsuario(),
                                null,
                                motivo,
                                List.of("LOTE", idLote.toString(), formulario.cantidad().toString()));
                ReclamacionOperacion operacion = reclamarOperacionIdempotente(
                                usuario.idUsuario(),
                                null,
                                "SALIDA",
                                motivo,
                                formulario.claveOperacion(),
                                huella);
                if (!operacion.nueva()) {
                        return operacion.idMovimiento();
                }

                loteRepositorio.buscarPorId(idLote)
                                .orElseThrow(() -> new IllegalArgumentException(
                                                "Lote no encontrado"));

                int filasActualizadas = loteRepositorio.descontarStock(
                                idLote, formulario.cantidad());

                if (filasActualizadas != 1) {
                        throw new IllegalArgumentException(
                                        "No hay existencias suficientes para registrar la salida");
                }

                repositorio.registrarDetalle(
                                operacion.idMovimiento(), idLote, formulario.cantidad());

                auditoria.registrarCambio(AccionAuditoria.SALIDA, "LOTE", idLote,
                                "movimiento: " + operacion.idMovimiento() + "; cantidad: " + formulario.cantidad()
                                                + "; motivo: " + formulario.motivo().strip());
                return operacion.idMovimiento();
        }

        private ReclamacionOperacion reclamarOperacionIdempotente(
                        Integer idUsuario,
                        Integer idOrden,
                        String tipo,
                        String motivo,
                        UUID claveOperacion,
                        String huella) {
                Optional<Integer> idNuevo = repositorio.registrarOperacionIdempotente(
                                idUsuario, idOrden, tipo, motivo, claveOperacion, huella);
                if (idNuevo.isPresent()) {
                        return new ReclamacionOperacion(idNuevo.get(), true);
                }

                var existente = repositorio.buscarPorClaveOperacion(claveOperacion)
                                .orElseThrow(() -> new IllegalStateException(
                                                "No se pudo recuperar la operación idempotente reclamada"));
                if (!Objects.equals(existente.idUsuario(), idUsuario)
                                || !Objects.equals(existente.idOrden(), idOrden)
                                || !Objects.equals(existente.tipo(), tipo)
                                || !Objects.equals(existente.motivo(), motivo)
                                || !Objects.equals(existente.huella(), huella)) {
                        throw new ResponseStatusException(
                                        HttpStatus.CONFLICT,
                                        "La clave de operación ya fue utilizada con otros datos");
                }
                return new ReclamacionOperacion(existente.idMovimiento(), false);
        }
}