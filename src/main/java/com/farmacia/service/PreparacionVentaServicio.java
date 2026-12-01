package com.farmacia.service;

import com.farmacia.dto.PreparacionVentaCambioFormulario;
import com.farmacia.estructuras.ListaEnlazada;
import com.farmacia.estructuras.PilaDeshacer;
import com.farmacia.model.LineaPreparacionVentaVista;
import com.farmacia.model.PreparacionVentaVista;
import com.farmacia.repository.MedicamentoRepositorio;
import com.farmacia.repository.UsuarioRepositorio;
import com.farmacia.service.politica.PoliticaDescuento;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.SessionScope;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

@Service
@SessionScope
public class PreparacionVentaServicio {
    public static final int MAX_LINEAS_PREPARACION = 100;

    private final MedicamentoRepositorio medicamentoRepositorio;
    private final UsuarioRepositorio usuarioRepositorio;
    private final LotePrioridadServicio lotePrioridadServicio;
    private final PoliticaDescuento politicaDescuento;
    private final ListaEnlazada<LineaPreparacionVentaVista> detalles = new ListaEnlazada<>();
    private final PilaDeshacer<List<LineaPreparacionVentaVista>> historial = new PilaDeshacer<>();
    private String usuarioPropietario;
    private UUID claveConfirmacion = UUID.randomUUID();

    /**
     * @param politicaDescuento regla de descuento por línea (Strategy); en producción, importe fijo
     */
    public PreparacionVentaServicio(MedicamentoRepositorio medicamentoRepositorio,
            UsuarioRepositorio usuarioRepositorio, LotePrioridadServicio lotePrioridadServicio,
            PoliticaDescuento politicaDescuento) {
        this.medicamentoRepositorio = medicamentoRepositorio;
        this.usuarioRepositorio = usuarioRepositorio;
        this.lotePrioridadServicio = lotePrioridadServicio;
        this.politicaDescuento = politicaDescuento;
    }

    public synchronized PreparacionVentaVista obtener(String nombreUsuario) {
        validarUsuario(nombreUsuario);
        return crearVista();
    }

    public synchronized PreparacionVentaVista agregar(String nombreUsuario,
            PreparacionVentaCambioFormulario formulario) {
        validarUsuario(nombreUsuario);
        if (formulario == null || formulario.idMedicamento() == null || formulario.idMedicamento() <= 0
                || formulario.cantidad() == null || formulario.cantidad() <= 0) {
            throw new IllegalArgumentException("Selecciona un medicamento y una cantidad mayor que cero");
        }
        var medicamento = medicamentoRepositorio.buscarPorId(formulario.idMedicamento())
                .filter(m -> m.activo())
                .orElseThrow(() -> new IllegalArgumentException("Medicamento no encontrado o inactivo"));
        var anterior = detalles.buscar(linea -> linea.idMedicamento().equals(formulario.idMedicamento()))
                .orElse(null);
        if (anterior == null && detalles.tamanio() >= MAX_LINEAS_PREPARACION) {
            throw new IllegalArgumentException(
                    "La preparación no puede superar los " + MAX_LINEAS_PREPARACION + " productos distintos");
        }
        int cantidad;
        try {
            cantidad = Math.addExact(formulario.cantidad(), anterior == null ? 0 : anterior.cantidad());
        } catch (ArithmeticException excepcion) {
            throw new IllegalArgumentException("La cantidad supera el límite permitido", excepcion);
        }
        // Si llega un descuento reemplaza al anterior; si no, se conserva y se revalida con la nueva cantidad.
        BigDecimal valorDescuento = formulario.descuento() != null ? formulario.descuento()
                : anterior == null ? null : anterior.descuento();
        BigDecimal bruto = medicamento.precioVenta().multiply(BigDecimal.valueOf(cantidad))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal descuento = politicaDescuento.calcular(bruto, valorDescuento);
        var lotes = lotePrioridadServicio.planificarSalida(formulario.idMedicamento(), cantidad);
        var linea = new LineaPreparacionVentaVista(medicamento.idMedicamento(), medicamento.codigo(),
                medicamento.nombre(), cantidad, medicamento.precioVenta(), descuento,
                bruto.subtract(descuento), lotes);
        guardarInstantanea();
        if (anterior == null) {
            detalles.agregar(linea);
        } else {
            detalles.reemplazar(actual -> actual.idMedicamento().equals(medicamento.idMedicamento()), linea);
        }
        cambiarClaveConfirmacion();
        return crearVista();
    }

    /**
     * Fija el descuento de una línea ya preparada (spec 004). Guarda una instantánea, de modo que
     * "Deshacer" restaura el descuento anterior.
     */
    public synchronized PreparacionVentaVista aplicarDescuento(String nombreUsuario, Integer idMedicamento,
            BigDecimal valorDescuento) {
        validarUsuario(nombreUsuario);
        var actual = detalles.buscar(linea -> linea.idMedicamento().equals(idMedicamento))
                .orElseThrow(() -> new IllegalArgumentException("El medicamento no está en la preparación"));
        BigDecimal bruto = actual.importeBruto();
        BigDecimal descuento = politicaDescuento.calcular(bruto, valorDescuento);
        var linea = new LineaPreparacionVentaVista(actual.idMedicamento(), actual.codigo(), actual.nombre(),
                actual.cantidad(), actual.precioUnitario(), descuento, bruto.subtract(descuento),
                actual.lotesFefo());
        guardarInstantanea();
        detalles.reemplazar(linea2 -> linea2.idMedicamento().equals(idMedicamento), linea);
        cambiarClaveConfirmacion();
        return crearVista();
    }

    /**
     * Modifica directamente la cantidad de una línea ya preparada.
     * Si la cantidad es 0 o menor, retira la línea. Si es mayor que 0, re-planifica con FEFO.
     * Registra una instantánea en la pila LIFO para permitir deshacer.
     */
    public synchronized PreparacionVentaVista modificarCantidad(String nombreUsuario, Integer idMedicamento,
            int nuevaCantidad) {
        validarUsuario(nombreUsuario);
        if (nuevaCantidad <= 0) {
            return retirar(nombreUsuario, idMedicamento);
        }
        var medicamento = medicamentoRepositorio.buscarPorId(idMedicamento)
                .filter(m -> m.activo())
                .orElseThrow(() -> new IllegalArgumentException("Medicamento no encontrado o inactivo"));
        var anterior = detalles.buscar(linea -> linea.idMedicamento().equals(idMedicamento))
                .orElseThrow(() -> new IllegalArgumentException("El medicamento no está en la preparación"));
        BigDecimal bruto = medicamento.precioVenta().multiply(BigDecimal.valueOf(nuevaCantidad))
                .setScale(2, RoundingMode.HALF_UP);

        int cantidadAnterior = anterior.cantidad();
        BigDecimal subtotalAnterior = anterior.importeBruto();
        BigDecimal valorDescuento;

        if (anterior.descuento() == null || anterior.descuento().signum() <= 0) {
            valorDescuento = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        } else if (nuevaCantidad < cantidadAnterior && subtotalAnterior.signum() > 0) {
            // Regla H-05: Conservar la proporción económica al reducir cantidad
            // nuevoDescuento = descuentoAnterior × (nuevoSubtotal / subtotalAnterior)
            valorDescuento = anterior.descuento()
                    .multiply(bruto)
                    .divide(subtotalAnterior, 2, RoundingMode.HALF_UP);
        } else {
            // Al aumentar o mantener la cantidad se conserva el descuento absoluto
            valorDescuento = anterior.descuento();
        }

        // El nuevo descuento nunca podrá superar el nuevo subtotal ni ser negativo
        if (valorDescuento.compareTo(bruto) > 0) {
            valorDescuento = bruto;
        }
        if (valorDescuento.signum() < 0) {
            valorDescuento = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal descuento = politicaDescuento.calcular(bruto, valorDescuento);
        var lotes = lotePrioridadServicio.planificarSalida(idMedicamento, nuevaCantidad);
        var linea = new LineaPreparacionVentaVista(medicamento.idMedicamento(), medicamento.codigo(),
                medicamento.nombre(), nuevaCantidad, medicamento.precioVenta(), descuento,
                bruto.subtract(descuento), lotes);
        guardarInstantanea();
        detalles.reemplazar(actual -> actual.idMedicamento().equals(idMedicamento), linea);
        cambiarClaveConfirmacion();
        return crearVista();
    }

    public synchronized PreparacionVentaVista retirar(String nombreUsuario, Integer idMedicamento) {
        validarUsuario(nombreUsuario);
        if (idMedicamento == null
                || detalles.buscar(linea -> linea.idMedicamento().equals(idMedicamento)).isEmpty()) {
            throw new IllegalArgumentException("El medicamento no está en la preparación");
        }
        guardarInstantanea();
        detalles.eliminar(linea -> linea.idMedicamento().equals(idMedicamento));
        cambiarClaveConfirmacion();
        return crearVista();
    }

    public synchronized PreparacionVentaVista deshacer(String nombreUsuario) {
        validarUsuario(nombreUsuario);
        historial.desapilar().ifPresent(instantanea -> {
            detalles.limpiar();
            instantanea.forEach(detalles::agregar);
            cambiarClaveConfirmacion();
        });
        return crearVista();
    }

    /** Vacía manualmente la preparación y el historial de deshacer. */
    public synchronized void limpiar(String nombreUsuario) {
        validarUsuario(nombreUsuario);
        detalles.limpiar();
        historial.limpiar();
        cambiarClaveConfirmacion();
    }

    /** Vacía solo la preparación confirmada, conservando su clave para permitir reintentos. */
    public synchronized void limpiarTrasConfirmar(String nombreUsuario, UUID claveConfirmacion) {
        validarUsuario(nombreUsuario);
        if (this.claveConfirmacion.equals(claveConfirmacion)) {
            detalles.limpiar();
            historial.limpiar();
        }
    }

    private void validarUsuario(String nombreUsuario) {
        var usuario = usuarioRepositorio.buscarPorNombreUsuario(nombreUsuario)
                .orElseThrow(() -> new AccessDeniedException("Usuario no autorizado"));
        if (!usuario.activo() || !(usuario.rol().equals("ADMINISTRADOR") || usuario.rol().equals("VENDEDOR"))) {
            throw new AccessDeniedException("Usuario no autorizado");
        }
        if (usuarioPropietario != null && !usuarioPropietario.equals(nombreUsuario)) {
            detalles.limpiar();
            historial.limpiar();
            cambiarClaveConfirmacion();
        }
        usuarioPropietario = nombreUsuario;
    }

    private void cambiarClaveConfirmacion() {
        claveConfirmacion = UUID.randomUUID();
    }

    private void guardarInstantanea() {
        historial.apilar(detalles.comoLista());
    }

    private PreparacionVentaVista crearVista() {
        var lineas = detalles.comoLista();
        BigDecimal cero = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal subtotal = lineas.stream().map(LineaPreparacionVentaVista::importeBruto)
                .reduce(cero, BigDecimal::add);
        BigDecimal descuentoTotal = lineas.stream().map(LineaPreparacionVentaVista::descuento)
                .reduce(cero, BigDecimal::add);
        return new PreparacionVentaVista(lineas, subtotal, descuentoTotal, subtotal.subtract(descuentoTotal),
                !historial.estaVacia(), claveConfirmacion);
    }
}
