package com.farmacia.model;

import java.math.BigDecimal;

/**
 * Proyección liviana de medicamento para el buscador de Caja POS,
 * incluyendo el primer lote vigente sugerido según FEFO.
 */
public record MedicamentoPosVista(
        Integer idMedicamento,
        String codigo,
        String nombre,
        String concentracion,
        String presentacion,
        BigDecimal precioVenta,
        Integer stockActual,
        String loteFefoSugerido) {
}
