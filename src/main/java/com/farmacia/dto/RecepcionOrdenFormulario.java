package com.farmacia.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * RecepcionOrdenFormulario
 * @param detalles
 * @param motivo
 * @param claveOperacion
 */
public record RecepcionOrdenFormulario(
        @NotEmpty(message = "Agrega al menos un producto recibido") @Valid List<@Valid DetalleRecepcionFormulario> detalles,
        @Size(max = 250, message = "El motivo admite hasta 250 caracteres") String motivo,
        @NotNull(message = "La clave de la operación es obligatoria") UUID claveOperacion) {}
