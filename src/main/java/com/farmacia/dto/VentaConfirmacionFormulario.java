package com.farmacia.dto;

import com.farmacia.model.MetodoPago;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

/**
 * Cuerpo de POST /ventas/confirmar.
 * Exige {@code metodoPago}; sin cliente, la venta se registra para "Público general".
 */
public record VentaConfirmacionFormulario(
        @Positive(message = "Selecciona un cliente válido") Integer idCliente,
        @NotNull(message = "El método de pago es obligatorio") MetodoPago metodoPago,
        @NotNull(message = "La clave de confirmación es obligatoria") UUID claveConfirmacion) {

    public VentaConfirmacionFormulario(Integer idCliente) {
        this(idCliente, null, null);
    }

    public VentaConfirmacionFormulario(Integer idCliente, MetodoPago metodoPago) {
        this(idCliente, metodoPago, null);
    }
}
