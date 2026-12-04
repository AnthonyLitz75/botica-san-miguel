package com.farmacia.service;

import com.farmacia.model.Medicamento;
import com.farmacia.model.MedicamentoPosVista;
import com.farmacia.repository.MedicamentoRepositorio;
import java.util.List;
import org.springframework.stereotype.Service;
import com.farmacia.dto.MedicamentoFormulario;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MedicamentoServicio {

    private static final String ENTIDAD = "MEDICAMENTO";
    private static final Pattern CONTIENE_LETRA = Pattern.compile("\\p{L}");
    private static final Pattern CONTIENE_UNIDAD_CONCENTRACION = Pattern.compile("[\\p{L}%]");
    private final MedicamentoRepositorio repositorio;
    private final AuditoriaServicio auditoria;

    public MedicamentoServicio(MedicamentoRepositorio repositorio, AuditoriaServicio auditoria) {
        this.repositorio = repositorio;
        this.auditoria = auditoria;
    }

    public List<Medicamento> listarActivos() {
        return repositorio.listarActivos();
    }

    public List<Medicamento> buscarActivos(String texto) {
        String textoLimpio = texto == null ? "" : texto.strip();
        return repositorio.buscarActivos(textoLimpio);
    }

    public List<MedicamentoPosVista> buscarParaPos(String texto, int limite) {
        String textoLimpio = texto == null ? "" : texto.strip();
        int tope = Math.clamp(limite, 1, 50);
        return repositorio.buscarParaPos(textoLimpio, tope);
    }

    @Transactional(rollbackFor = Exception.class)
    public Integer guardar(MedicamentoFormulario formulario) {
        MedicamentoFormulario limpio = limpiarDatos(formulario);
        Integer id = repositorio.guardar(limpio);
        auditoria.registrarCambio(AccionAuditoria.CREAR, ENTIDAD, id,
                "codigo: " + limpio.codigo() + "; nombre: " + limpio.nombre()
                        + "; precio_venta: " + limpio.precioVenta());
        return id;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean actualizar(Integer id, MedicamentoFormulario formulario) {
        MedicamentoFormulario limpio = limpiarDatos(formulario);
        var anterior = repositorio.buscarPorId(id);
        int filasActualizadas = repositorio.actualizar(id, limpio);
        if (filasActualizadas == 1) {
            String detalle = anterior.map(a -> new DiferenciaCampos()
                    .campo("codigo", a.codigo(), limpio.codigo())
                    .campo("nombre", a.nombre(), limpio.nombre())
                    .campo("concentracion", a.concentracion(), limpio.concentracion())
                    .campo("presentacion", a.presentacion(), limpio.presentacion())
                    .campo("unidad_control", a.unidadControl(), limpio.unidadControl())
                    .campo("precio_venta", a.precioVenta(), limpio.precioVenta())
                    .campo("stock_minimo", a.stockMinimo(), limpio.stockMinimo())
                    .campo("id_categoria", a.idCategoria(), limpio.idCategoria())
                    .describir()).orElse(null);
            auditoria.registrarCambio(AccionAuditoria.EDITAR, ENTIDAD, id, detalle);
        }
        return filasActualizadas == 1;
    }

    private MedicamentoFormulario limpiarDatos(
            MedicamentoFormulario formulario) {
        String nombre = normalizarTexto(formulario.nombre());
        String presentacion = normalizarTexto(formulario.presentacion());
        String concentracion = formulario.concentracion() == null
                ? null
                : formulario.concentracion().strip();

        if (!CONTIENE_LETRA.matcher(nombre).find()) {
            throw new IllegalArgumentException("El nombre del medicamento debe incluir al menos una letra");
        }
        if (!CONTIENE_LETRA.matcher(presentacion).find()) {
            throw new IllegalArgumentException("La presentación debe incluir al menos una letra");
        }
        if (concentracion != null
                && !concentracion.isBlank()
                && !CONTIENE_UNIDAD_CONCENTRACION.matcher(concentracion).find()) {
            throw new IllegalArgumentException("La concentración debe incluir unidades o el símbolo de porcentaje");
        }

        return new MedicamentoFormulario(
                formulario.codigo().strip(),
                nombre,
                concentracion,
                presentacion,
                formulario.unidadControl().strip(),
                formulario.precioVenta(),
                formulario.stockMinimo(),
                formulario.idCategoria());
    }

    private String normalizarTexto(String texto) {
        return texto == null ? "" : texto.strip();
    }

    public Optional<Medicamento> buscarPorId(Integer id) {
        return repositorio.buscarPorId(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean desactivar(Integer id) {
        int filasActualizadas = repositorio.desactivar(id);
        if (filasActualizadas == 1) {
            auditoria.registrarCambio(AccionAuditoria.DESACTIVAR, ENTIDAD, id, null);
        }
        return filasActualizadas == 1;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean activar(Integer id) {
        int filasActualizadas = repositorio.activar(id);
        if (filasActualizadas == 1) {
            auditoria.registrarCambio(AccionAuditoria.ACTIVAR, ENTIDAD, id, null);
        }
        return filasActualizadas == 1;
    }

    public List<Medicamento> buscarPorEstado(String texto, boolean activo) {
        String textoLimpio = texto == null ? "" : texto.strip();
        return repositorio.buscarPorEstado(textoLimpio, activo);
    }

    public List<Medicamento> buscarActivosPorCategorias(String texto, List<Integer> idsCategorias) {
        String textoLimpio = texto == null ? "" : texto.strip();
        return repositorio.buscarPorEstadoYCategorias(textoLimpio, true, idsCategorias);
    }
}
