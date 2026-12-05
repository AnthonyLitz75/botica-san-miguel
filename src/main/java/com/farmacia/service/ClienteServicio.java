package com.farmacia.service;

import com.farmacia.dto.ClienteFormulario;
import com.farmacia.exception.ValidacionClienteException;
import com.farmacia.exception.ValidacionContactoException;
import com.farmacia.model.Cliente;
import com.farmacia.model.ClienteResumenVista;
import com.farmacia.repository.ClienteRepositorio;
import com.farmacia.util.NormalizadorContacto;
import com.farmacia.util.ValidadorRucPeruano;
import com.farmacia.util.ValidadorTelefonoPeruano;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClienteServicio {
    private static final String ENTIDAD = "CLIENTE";
    private static final Pattern CONTIENE_LETRA = Pattern.compile(".*\\p{L}.*", Pattern.DOTALL);
    private final ClienteRepositorio repositorio;
    private final AuditoriaServicio auditoria;
    private final int umbralClienteFrecuente;

    @Autowired
    public ClienteServicio(ClienteRepositorio repositorio, AuditoriaServicio auditoria,
            @Value("${botica.cliente-frecuente-minimo-compras:10}") int umbralClienteFrecuente) {
        this.repositorio = repositorio;
        this.auditoria = auditoria;
        this.umbralClienteFrecuente = umbralClienteFrecuente;
    }

    public ClienteServicio(ClienteRepositorio repositorio, AuditoriaServicio auditoria) {
        this(repositorio, auditoria, 10);
    }

    public boolean esClienteFrecuente(long compras) {
        return compras >= umbralClienteFrecuente;
    }

    public int getUmbralClienteFrecuente() {
        return umbralClienteFrecuente;
    }

    public List<ClienteResumenVista> listar(String texto) {
        List<ClienteResumenVista> clientes = repositorio.listar(texto == null ? "" : texto.strip());
        return clientes.stream()
                .map(c -> c.conFrecuencia(esClienteFrecuente(c.compras())))
                .toList();
    }

    public List<ClienteResumenVista> listar(String texto, int limite) {
        int tope = Math.clamp(limite, 1, 50);
        List<ClienteResumenVista> clientes = repositorio.listar(texto == null ? "" : texto.strip(), tope);
        return clientes.stream()
                .map(c -> c.conFrecuencia(esClienteFrecuente(c.compras())))
                .toList();
    }

    public Optional<Cliente> buscarPorId(Integer id) {
        return repositorio.buscarPorId(id);
    }

    public Optional<Cliente> buscarPorDocumento(String tipoDocumento, String numeroDocumento) {
        ClienteFormulario limpio = limpiarDatos(new ClienteFormulario(
                tipoDocumento, numeroDocumento, "Consulta", null, null));
        validarDocumento(limpio);
        return repositorio.buscarPorDocumento(limpio.tipoDocumento(), limpio.numeroDocumento());
    }

    @Transactional(rollbackFor = Exception.class)
    public Integer guardar(ClienteFormulario formulario) {
        ClienteFormulario limpio = limpiarDatos(formulario);
        validarDocumento(limpio);
        if (repositorio.existeDocumento(limpio.tipoDocumento(), limpio.numeroDocumento(), null)) {
            throw new DuplicateKeyException("Ya existe un cliente con este documento");
        }
        ValidadorUnicidadContacto.validar(
                repositorio::buscarTitularPorCorreo,
                repositorio::buscarTitularPorTelefono,
                limpio.correo(),
                limpio.telefono(),
                null);

        try {
            Integer id = repositorio.guardar(limpio);
            // Datos personales: la bitácora no guarda documento, nombre ni contacto del cliente.
            auditoria.registrarCambio(AccionAuditoria.CREAR, ENTIDAD, id, "tipo_documento: " + limpio.tipoDocumento());
            return id;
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

    @Transactional(rollbackFor = Exception.class)
    public boolean actualizar(Integer id, ClienteFormulario formulario) {
        var anterior = repositorio.buscarPorId(id);
        if (anterior.isEmpty()) {
            return false;
        }
        ClienteFormulario limpio = limpiarDatos(formulario);
        validarDocumento(limpio);
        if (repositorio.existeDocumento(limpio.tipoDocumento(), limpio.numeroDocumento(), id)) {
            throw new DuplicateKeyException("Ya existe un cliente con este documento");
        }
        ValidadorUnicidadContacto.validar(
                repositorio::buscarTitularPorCorreo,
                repositorio::buscarTitularPorTelefono,
                limpio.correo(),
                limpio.telefono(),
                id);

        try {
            boolean actualizado = repositorio.actualizar(id, limpio) == 1;
            if (actualizado) {
                var a = anterior.get();
                // Datos personales: solo se registran los nombres de los campos modificados.
                String detalle = new DiferenciaCampos()
                        .campoSinValores("tipo_documento", a.tipoDocumento(), limpio.tipoDocumento())
                        .campoSinValores("numero_documento", a.numeroDocumento(), limpio.numeroDocumento())
                        .campoSinValores("nombre_completo", a.nombreCompleto(), limpio.nombreCompleto())
                        .campoSinValores("telefono", a.telefono(), limpio.telefono())
                        .campoSinValores("correo", a.correo(), limpio.correo())
                        .describir();
                auditoria.registrarCambio(AccionAuditoria.EDITAR, ENTIDAD, id, "Campos modificados: " + detalle);
            }
            return actualizado;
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

    @Transactional(rollbackFor = Exception.class)
    public boolean eliminar(Integer id) {
        if (id == null) {
            return false;
        }
        var existente = repositorio.buscarPorId(id);
        if (existente.isEmpty()) {
            return false;
        }
        if (repositorio.eliminar(id) > 0) {
            // Datos personales: la bitácora no guarda documento, nombre ni contacto del cliente.
            auditoria.registrarCambio(AccionAuditoria.ELIMINAR, ENTIDAD, id,
                    "tipo_documento: " + existente.get().tipoDocumento());
            return true;
        }
        return false;
    }

    private ClienteFormulario limpiarDatos(ClienteFormulario formulario) {
        if (formulario == null) {
            throw new IllegalArgumentException("Los datos del cliente son obligatorios");
        }
        String nombreCompleto = limpiarObligatorio(formulario.nombreCompleto());
        if (!CONTIENE_LETRA.matcher(nombreCompleto).matches()) {
            throw new ValidacionClienteException("nombreCompleto",
                    "El nombre debe contener al menos una letra");
        }
        if (!ValidadorTelefonoPeruano.esValido(formulario.telefono())) {
            throw new ValidacionClienteException("telefono",
                    "El teléfono debe tener 8 o 9 dígitos nacionales y puede incluir el prefijo +51");
        }
        return new ClienteFormulario(
                limpiarObligatorio(formulario.tipoDocumento()).toUpperCase(),
                limpiarObligatorio(formulario.numeroDocumento()),
                nombreCompleto,
                NormalizadorContacto.normalizarTelefono(formulario.telefono()),
                NormalizadorContacto.normalizarCorreo(formulario.correo()));
    }

    private String limpiarObligatorio(String valor) {
        return valor == null ? "" : valor.strip();
    }

    private String limpiarOpcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }

    private void validarDocumento(ClienteFormulario formulario) {
        boolean documentoValido = switch (formulario.tipoDocumento()) {
            case "DNI" -> formulario.numeroDocumento().matches("[0-9]{8}");
            case "RUC" -> ValidadorRucPeruano.esValido(formulario.numeroDocumento());
            default -> false;
        };
        if (!documentoValido) {
            String mensaje = "RUC".equals(formulario.tipoDocumento())
                    ? "El RUC debe tener 11 dígitos, prefijo tributario y dígito de control válidos"
                    : "El DNI debe contener exactamente 8 dígitos";
            throw new ValidacionClienteException("numeroDocumento", mensaje);
        }
    }
}
