package com.farmacia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.farmacia.exception.ValidacionCategoriaException;
import com.farmacia.model.Categoria;
import com.farmacia.repository.CategoriaRepositorio;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CategoriaServicioValidacionTest {

    @Mock
    private CategoriaRepositorio categoriaRepositorio;

    @Mock
    private AuditoriaServicio auditoriaServicio;

    private CategoriaServicio servicio;

    @BeforeEach
    void setUp() {
        servicio = new CategoriaServicio(categoriaRepositorio, auditoriaServicio);
    }

    @Test
    void rechazaNombreConSecuenciaNumericaLarga() {
        ValidacionCategoriaException error = assertThrows(
                ValidacionCategoriaException.class,
                () -> servicio.crear("ddsa232132132123", null));

        assertEquals("nombre", error.getCampo());
        verify(categoriaRepositorio, never()).guardar(anyString(), any());
    }

    @Test
    void rechazaNombreSinLetras() {
        for (String nombre : new String[] {"12345", "---"}) {
            ValidacionCategoriaException error = assertThrows(
                    ValidacionCategoriaException.class,
                    () -> servicio.crear(nombre, null));
            assertEquals("nombre", error.getCampo());
        }

        verify(categoriaRepositorio, never()).guardar(anyString(), any());
    }

    @Test
    void rechazaNombreQueSuperaCienCaracteres() {
        ValidacionCategoriaException error = assertThrows(
                ValidacionCategoriaException.class,
                () -> servicio.crear("A".repeat(101), null));

        assertEquals("nombre", error.getCampo());
        verify(categoriaRepositorio, never()).guardar(anyString(), any());
    }

    @Test
    void aceptaNombresConNumerosValidos() {
        for (String nombre : new String[] {"Vitamina B12", "COVID-19"}) {
            when(categoriaRepositorio.buscarPorPadreYNombre(null, nombre)).thenReturn(Optional.empty());
            when(categoriaRepositorio.guardar(nombre, null)).thenReturn(1);

            assertEquals(1, servicio.crear(nombre, null));
        }
    }

    @Test
    void normalizaEspaciosAntesDePersistir() {
        when(categoriaRepositorio.buscarPorPadreYNombre(null, "Vitaminas y suplementos"))
                .thenReturn(Optional.empty());
        when(categoriaRepositorio.guardar("Vitaminas y suplementos", null)).thenReturn(8);

        assertEquals(8, servicio.crear("  Vitaminas\t   y suplementos  ", null));

        verify(categoriaRepositorio).guardar("Vitaminas y suplementos", null);
    }

    @Test
    void normalizaEspaciosAntesDeComprobarUnicidad() {
        when(categoriaRepositorio.buscarPorPadreYNombre(null, "Vitaminas y suplementos"))
                .thenReturn(Optional.of(new Categoria(4, "Vitaminas y suplementos", null, true)));

        ValidacionCategoriaException error = assertThrows(
                ValidacionCategoriaException.class,
                () -> servicio.crear("  Vitaminas    y suplementos  ", null));

        assertEquals("nombre", error.getCampo());
        verify(categoriaRepositorio).buscarPorPadreYNombre(null, "Vitaminas y suplementos");
        verify(categoriaRepositorio, never()).guardar(anyString(), any());
    }

    @Test
    void reportaPadreInactivoEnElCampoIdPadre() {
        when(categoriaRepositorio.buscarPorId(99))
                .thenReturn(Optional.of(new Categoria(99, "Inactiva", null, false)));

        ValidacionCategoriaException error = assertThrows(
                ValidacionCategoriaException.class,
                () -> servicio.crear("Analgésicos", 99));

        assertEquals("idPadre", error.getCampo());
        verify(categoriaRepositorio, never()).guardar(anyString(), any());
    }

    @Test
    void reportaErroresDePadreEnElCampoIdPadre() {
        when(categoriaRepositorio.buscarPorId(99)).thenReturn(Optional.empty());

        ValidacionCategoriaException error = assertThrows(
                ValidacionCategoriaException.class,
                () -> servicio.crear("Analgésicos", 99));

        assertEquals("idPadre", error.getCampo());
        verify(categoriaRepositorio, never()).guardar(anyString(), any());
    }

    @Test
    void reportaIntentoDeMoverCategoriaASiMismaEnElCampoIdPadre() {
        Categoria categoria = new Categoria(2, "AINEs", 1, true);
        when(categoriaRepositorio.buscarPorId(2)).thenReturn(Optional.of(categoria));

        ValidacionCategoriaException error = assertThrows(
                ValidacionCategoriaException.class,
                () -> servicio.actualizar(2, "AINEs", 2));

        assertEquals("idPadre", error.getCampo());
        verify(categoriaRepositorio, never()).actualizar(eq(2), anyString(), any());
    }
}
