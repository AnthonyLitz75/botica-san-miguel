package com.farmacia.service;

import com.farmacia.dto.ProveedorFormulario;
import com.farmacia.exception.ValidacionContactoException;
import com.farmacia.exception.ValidacionProveedorException;
import com.farmacia.model.Proveedor;
import com.farmacia.repository.ProveedorRepositorio;
import com.farmacia.util.NormalizadorContacto;
import com.farmacia.util.ValidadorRucPeruano;
import com.farmacia.util.ValidadorTelefonoPeruano;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProveedorServicio {

    private static final String ENTIDAD = "PROVEEDOR";
    private static final Pattern CONTIENE_LETRA = Pattern.compile(".*\\p{L}.*", Pattern.DOTALL);
    private final ProveedorRepositorio repositorio;
    private final AuditoriaServicio auditoria;

    public ProveedorServicio(ProveedorRepositorio repositorio, AuditoriaServicio auditoria) {
        this.repositorio = repositorio;
        this.auditoria = auditoria;
    }

    public List<Proveedor> listarActivos() {
        return repositorio.listarActivos();
    }

    @Transactional(rollbackFor = Exception.class)
    public void guardar(ProveedorFormulario formulario) {
        ProveedorFormulario limpio = limpiarDatos(formulario);
        validarRuc(limpio.ruc());
        ValidadorUnicidadContacto.validar(
                repositorio::buscarTitularPorCorreo,
                repositorio::buscarTitularPorTelefono,
                limpio.correo(),
                limpio.telefono(),
                null);

        try {
            repositorio.guardar(limpio);
            // El repositorio no devuelve el id: el proveedor se identifica por su RUC (único).
            auditoria.registrarCambio(AccionAuditoria.CREAR, ENTIDAD, limpio.ruc(),
                    "razon_social: " + limpio.razonSocial());
        } catch (DataIntegrityViolationException ex) {
            ValidacionContactoException errorContacto = ValidadorUnicidadContacto.traducirExcepcionIndice(
                    ex, repositorio::buscarTitularPorCorreo, repositorio::buscarTitularPorTelefono,
                    limpio.correo(), limpio.telefono(), null);
            if (errorContacto != null) {
                throw errorContacto;
            }
            throw ex;
        }
    }

    public Optional<Proveedor> buscarPorId(Integer id) {
        return repositorio.buscarPorId(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean actualizar(Integer id, ProveedorFormulario formulario) {
        ProveedorFormulario limpio = limpiarDatos(formulario);
        Optional<Proveedor> anterior = repositorio.buscarPorId(id);
        validarRuc(limpio.ruc());
        ValidadorUnicidadContacto.validar(
                repositorio::buscarTitularPorCorreo,
                repositorio::buscarTitularPorTelefono,
                limpio.correo(),
                limpio.telefono(),
                id);

        try {
            int filasActualizadas = repositorio.actualizar(id, limpio);
            if (filasActualizadas == 1) {
                String detalle = anterior.map(a -> new DiferenciaCampos()
                        .campo("ruc", a.ruc(), limpio.ruc())
                        .campo("razon_social", a.razonSocial(), limpio.razonSocial())
                        .campo("telefono", a.telefono(), limpio.telefono())
                        .campo("correo", a.correo(), limpio.correo())
                        .campo("direccion", a.direccion(), limpio.direccion())
                        .describir()).orElse(null);
                auditoria.registrarCambio(AccionAuditoria.EDITAR, ENTIDAD, id, detalle);
            }
            return filasActualizadas == 1;
        } catch (DataIntegrityViolationException ex) {
            ValidacionContactoException errorContacto = ValidadorUnicidadContacto.traducirExcepcionIndice(
                    ex, repositorio::buscarTitularPorCorreo, repositorio::buscarTitularPorTelefono,
                    limpio.correo(), limpio.telefono(), id);
            if (errorContacto != null) {
                throw errorContacto;
            }
            throw ex;
        }
    }

    private ProveedorFormulario limpiarDatos(ProveedorFormulario formulario) {
        if (formulario == null) {
            throw new IllegalArgumentException("El formulario del proveedor es obligatorio");
        }
        String razonSocial = formulario.razonSocial() == null ? "" : formulario.razonSocial().strip();
        if (razonSocial.isBlank() || !CONTIENE_LETRA.matcher(razonSocial).matches()) {
            throw new ValidacionProveedorException("razonSocial",
                    "La razón social debe contener al menos una letra");
        }
        String direccion = limpiarOpcional(formulario.direccion());
        if (direccion != null && !CONTIENE_LETRA.matcher(direccion).matches()) {
            throw new ValidacionProveedorException("direccion",
                    "La dirección debe contener al menos una letra");
        }

        return new ProveedorFormulario(
                formulario.ruc() == null ? "" : formulario.ruc().strip(),
                razonSocial,
                normalizarTelefonoValidado(formulario.telefono()),
                NormalizadorContacto.normalizarCorreo(formulario.correo()),
                direccion);
    }

    private String normalizarTelefonoValidado(String telefono) {
        if (telefono == null || telefono.isBlank()) {
            return null;
        }
        if (!ValidadorTelefonoPeruano.tieneFormatoPermitido(telefono)) {
            throw new ValidacionProveedorException("telefono",
                    "El teléfono solo debe usar dígitos, separadores y el prefijo +51");
        }

        String telefonoNormalizado = NormalizadorContacto.normalizarTelefono(telefono);
        if (!ValidadorTelefonoPeruano.esValido(telefono)) {
            throw new ValidacionProveedorException("telefono",
                    "El teléfono debe tener 8 o 9 dígitos nacionales; puedes incluir el prefijo +51");
        }
        return telefonoNormalizado;
    }

    private void validarRuc(String ruc) {
        if (!ValidadorRucPeruano.esValido(ruc)) {
            throw new ValidacionProveedorException("ruc",
                    "El RUC no es válido; revisa el prefijo y el dígito de control");
        }
    }

    private String limpiarOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }

        return valor.strip();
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

    public List<Proveedor> listarPorEstado(boolean activo) {
        return repositorio.listarPorEstado(activo);
    }

    public List<Proveedor> buscarPorEstado(String texto, boolean activo) {
        String textoLimpio = texto == null ? "" : texto.strip();
        return repositorio.buscarPorEstado(textoLimpio, activo);
    }
}