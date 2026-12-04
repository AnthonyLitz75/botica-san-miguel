package com.farmacia.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClienteResumenVistaTest {

    @Test
    @DisplayName("fragmento() devuelve cliente_dni para DNI y cliente_ruc en cualquier otro caso")
    void fragmentoSegunTipoDocumento() {
        var dni = new ClienteResumenVista(1, "DNI", "12345678", "Ana Pérez", null, null, 0L);
        var ruc = new ClienteResumenVista(2, "RUC", "20100070970", "Botica S.A.C.", null, null, 0L);
        var otro = new ClienteResumenVista(3, null, "00000000", "Sin tipo", null, null, 0L);

        assertEquals("cliente_dni", dni.fragmento());
        assertEquals("cliente_ruc", ruc.fragmento());
        assertEquals("cliente_ruc", otro.fragmento());
    }
}
