package com.farmacia.service;

import com.farmacia.dto.ClienteFormulario;
import com.farmacia.exception.ClienteConVentasException;
import com.farmacia.exception.ValidacionClienteException;
import com.farmacia.model.Cliente;
import com.farmacia.repository.ClienteRepositorio;
import java.sql.SQLException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class ClienteServicioValidacionTest {

    @Mock
    private ClienteRepositorio repositorio;

    @Mock
    private AuditoriaServicio auditoria;

    private ClienteServicio servicio;

    @BeforeEach
    void setUp() {
        servicio = new ClienteServicio(repositorio, auditoria);
    }

    @Test
    @DisplayName("No guarda un nombre compuesto solo por números y devuelve el campo")
    void rechazaNombreSinLetras() {
        assertThatThrownBy(() -> servicio.guardar(
                new ClienteFormulario("DNI", "12345678", "2323123", null, null)))
                .isInstanceOf(ValidacionClienteException.class)
                .satisfies(error -> assertThat(((ValidacionClienteException) error).getCampo())
                        .isEqualTo("nombreCompleto"));
    }

    @Test
    @DisplayName("Rechaza teléfono demasiado largo antes de normalizar y guardar")
    void rechazaTelefonoFueraDeLongitudNacional() {
        assertThatThrownBy(() -> servicio.guardar(
                new ClienteFormulario("DNI", "12345678", "Ana Pérez", "1234567890123", null)))
                .isInstanceOf(ValidacionClienteException.class)
                .satisfies(error -> assertThat(((ValidacionClienteException) error).getCampo())
                        .isEqualTo("telefono"));
    }

    @Test
    @DisplayName("Rechaza RUC con dígito de control inválido en el servicio")
    void rechazaRucConDigitoDeControlInvalido() {
        assertThatThrownBy(() -> servicio.guardar(
                new ClienteFormulario("RUC", "20123456789", "Distribuidora Andina", null, null)))
                .isInstanceOf(ValidacionClienteException.class)
                .satisfies(error -> assertThat(((ValidacionClienteException) error).getCampo())
                        .isEqualTo("numeroDocumento"));
    }

    @Test
    @DisplayName("Acepta RUC válido y normaliza teléfono peruano de ocho dígitos con +51")
    void guardaDatosValidosConTelefonoNormalizado() {
        when(repositorio.existeDocumento("RUC", "20100070970", null)).thenReturn(false);
        when(repositorio.guardar(any())).thenReturn(9);
        var captor = ArgumentCaptor.forClass(ClienteFormulario.class);

        assertThat(servicio.guardar(new ClienteFormulario(
                "RUC", "20100070970", "Distribuidora Andina", "+51 1 234 5678", null))).isEqualTo(9);

        verify(repositorio).guardar(captor.capture());
        assertThat(captor.getValue().telefono()).isEqualTo("12345678");
    }

    @Test
    @DisplayName("Rechaza RUC inválido aunque el cliente histórico no lo cambie")
    void actualizarRechazaRucLegadoInvalidoSinCambios() {
        when(repositorio.buscarPorId(4)).thenReturn(java.util.Optional.of(
                new Cliente(4, "RUC", "20123456789", "Distribuidora Andina", null, null)));

        assertThatThrownBy(() -> servicio.actualizar(4, new ClienteFormulario(
                "RUC", "20123456789", "Distribuidora Andina Actualizada", null, null)))
                .isInstanceOf(ValidacionClienteException.class);
        verify(repositorio, never()).actualizar(eq(4), any());
    }

    @Test
    @DisplayName("Rechaza buscar clientes con un RUC inválido")
    void buscarPorDocumentoRechazaRucInvalido() {
        assertThatThrownBy(() -> servicio.buscarPorDocumento("RUC", "20123456789"))
                .isInstanceOf(ValidacionClienteException.class);
        verify(repositorio, never()).buscarPorDocumento(any(), any());
    }

    @Test
    @DisplayName("Eliminar cliente con id nulo o inexistente devuelve false sin auditar")
    void eliminarClienteInexistenteONuloDevuelveFalse() {
        when(repositorio.buscarPorId(99)).thenReturn(Optional.empty());

        assertThat(servicio.eliminar(null)).isFalse();
        assertThat(servicio.eliminar(99)).isFalse();
        verify(repositorio, never()).eliminar(any());
        verify(auditoria, never()).registrarCambio(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Eliminar cliente existente sin ventas devuelve true y registra auditoría sin PII")
    void eliminarClienteSinVentasRegistraAuditoria() {
        when(repositorio.buscarPorId(7)).thenReturn(Optional.of(
                new Cliente(7, "RUC", "20100070970", "Botica Demo", null, null)));
        when(repositorio.eliminar(7)).thenReturn(1);

        assertThat(servicio.eliminar(7)).isTrue();
        verify(auditoria).registrarCambio(AccionAuditoria.ELIMINAR, "CLIENTE", 7, "tipo_documento: RUC");
    }

    @Test
    @DisplayName("Eliminar cliente con ventas propaga ClienteConVentasException sin registrar auditoría")
    void eliminarClienteConVentasPropagaExcepcionSinAuditar() {
        when(repositorio.buscarPorId(7)).thenReturn(Optional.of(
                new Cliente(7, "DNI", "12345678", "Ana Pérez", null, null)));
        when(repositorio.eliminar(7)).thenThrow(new ClienteConVentasException(
                ClienteRepositorio.MENSAJE_CLIENTE_CON_VENTAS));

        assertThatThrownBy(() -> servicio.eliminar(7))
                .isInstanceOf(ClienteConVentasException.class)
                .hasMessage(ClienteRepositorio.MENSAJE_CLIENTE_CON_VENTAS);
        verify(auditoria, never()).registrarCambio(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Repositorio traduce excepción P0001 del trigger a ClienteConVentasException")
    void repositorioTraduceExcepcionTriggerP0001() {
        JdbcTemplate jdbcMock = org.mockito.Mockito.mock(JdbcTemplate.class);
        ClienteRepositorio repoReal = new ClienteRepositorio(jdbcMock);

        when(jdbcMock.queryForObject("SELECT EXISTS (SELECT 1 FROM venta WHERE id_cliente = ?)", Boolean.class, 15))
                .thenReturn(false);
        SQLException sqlEx = new SQLException("No se puede eliminar el cliente 15: tiene ventas registradas", "P0001");
        when(jdbcMock.update("DELETE FROM cliente WHERE id_cliente = ?", 15))
                .thenThrow(new UncategorizedSQLException("delete", "DELETE FROM cliente WHERE id_cliente = ?", sqlEx));

        assertThatThrownBy(() -> repoReal.eliminar(15))
                .isInstanceOf(ClienteConVentasException.class)
                .hasMessage(ClienteRepositorio.MENSAJE_CLIENTE_CON_VENTAS);
    }
}
