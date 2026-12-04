package com.farmacia.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/** Estado de la preparación: total = subtotal − descuentoTotal. */
public record PreparacionVentaVista(
        List<LineaPreparacionVentaVista> detalles,
        BigDecimal subtotal,
        BigDecimal descuentoTotal,
        BigDecimal total,
        boolean puedeDeshacer,
        UUID claveConfirmacion) {
    public PreparacionVentaVista {
        detalles = List.copyOf(detalles);
    }

    public PreparacionVentaVista(List<LineaPreparacionVentaVista> detalles, BigDecimal subtotal,
            BigDecimal descuentoTotal, BigDecimal total, boolean puedeDeshacer) {
        this(detalles, subtotal, descuentoTotal, total, puedeDeshacer, UUID.randomUUID());
    }

    /** Vista sin descuentos aplicados (asigna {@code descuentoTotal = 0.00} y {@code subtotal = total}). */
    public PreparacionVentaVista(List<LineaPreparacionVentaVista> detalles, BigDecimal total, boolean puedeDeshacer) {
        this(detalles, total, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), total, puedeDeshacer);
    }
}
