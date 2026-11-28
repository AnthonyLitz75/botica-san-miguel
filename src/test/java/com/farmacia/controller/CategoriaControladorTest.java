package com.farmacia.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.farmacia.config.SeguridadConfiguracion;
import com.farmacia.estructuras.ArbolCategorias;
import com.farmacia.exception.ValidacionCategoriaException;
import com.farmacia.model.Categoria;
import com.farmacia.service.CategoriaServicio;
import com.farmacia.service.UsuarioDetallesServicio;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CategoriaControlador.class)
@Import({SeguridadConfiguracion.class, NavegacionCompartida.class})
class CategoriaControladorTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CategoriaServicio categoriaServicio;

    @MockitoBean
    private UsuarioDetallesServicio usuarioDetallesServicio;

    @MockitoBean
    private com.farmacia.service.AuditoriaServicio auditoriaServicio;

    @MockitoBean
    private com.farmacia.service.AlertaInventarioServicio alertaInventarioServicio;

    @Test
    @DisplayName("GET /categorias muestra el árbol con atributos del modelo e información de usuario en navegación")
    void getCategoriasMuestraArbol() throws Exception {
        ArbolCategorias arbol = new ArbolCategorias();
        arbol.insertar(1, "Analgésicos", null);
        when(categoriaServicio.arbol()).thenReturn(arbol);
        when(categoriaServicio.arbolCompleto()).thenReturn(arbol);
        when(categoriaServicio.listarActivas()).thenReturn(List.of(new Categoria(1, "Analgésicos", null, true)));
        when(categoriaServicio.listarTodas()).thenReturn(List.of(new Categoria(1, "Analgésicos", null, true)));

        mvc.perform(get("/categorias").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/arbol"))
                .andExpect(model().attributeExists("arbol", "categorias", "totalCategorias", "raices", "stockPorRama", "alertasPorRama"))
                .andExpect(model().attribute("nombreUsuario", "admin"))
                .andExpect(model().attribute("rolUsuario", "Administrador"));
    }

    @ParameterizedTest(name = "GET /categorias con {0} no muestra botones ni modal de gestión")
    @ValueSource(strings = {"VENDEDOR", "ALMACENERO", "COMPRAS"})
    @DisplayName("GET /categorias oculta los botones y el modal de gestión a roles sin permiso")
    void getCategorias_rolSinPermisoDeGestion_noMuestraBotonesNiModal(String rol) throws Exception {
        prepararArbolConUnaCategoria();

        mvc.perform(get("/categorias").with(user("usuario").roles(rol)))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/arbol"))
                .andExpect(content().string(not(containsString("Nueva categoría"))))
                .andExpect(content().string(not(containsString("data-modal-open=\"modal-nueva-categoria\""))))
                .andExpect(content().string(not(containsString("id=\"modal-nueva-categoria\""))))
                .andExpect(content().string(not(containsString("Usa + para añadir una subcategoría"))))
                .andExpect(model().attribute("puedeGestionarCategorias", false));
    }

    @Test
    @DisplayName("GET /categorias con ADMINISTRADOR muestra los botones y el modal de gestión")
    void getCategorias_administrador_muestraBotonesYModal() throws Exception {
        prepararArbolConUnaCategoria();

        mvc.perform(get("/categorias").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/arbol"))
                .andExpect(content().string(containsString("Nueva categoría")))
                .andExpect(content().string(containsString("data-modal-open=\"modal-nueva-categoria\"")))
                .andExpect(content().string(containsString("id=\"modal-nueva-categoria\"")))
                .andExpect(content().string(containsString("Usa + para añadir una subcategoría")))
                .andExpect(model().attribute("puedeGestionarCategorias", true));
    }

    private void prepararArbolConUnaCategoria() {
        ArbolCategorias arbol = new ArbolCategorias();
        arbol.insertar(1, "Analgésicos", null);
        when(categoriaServicio.arbol()).thenReturn(arbol);
        when(categoriaServicio.arbolCompleto()).thenReturn(arbol);
        when(categoriaServicio.listarActivas()).thenReturn(List.of(new Categoria(1, "Analgésicos", null, true)));
        when(categoriaServicio.listarTodas()).thenReturn(List.of(new Categoria(1, "Analgésicos", null, true)));
    }

    private void prepararArbolConCategoriaInactiva() {
        Categoria activa = new Categoria(1, "Analgésicos", null, true);
        Categoria inactiva = new Categoria(2, "AINEs", 1, false);
        ArbolCategorias arbolActivas = new ArbolCategorias();
        arbolActivas.insertar(1, "Analgésicos", null);
        ArbolCategorias arbolCompleto = new ArbolCategorias();
        arbolCompleto.insertar(1, "Analgésicos", null);
        arbolCompleto.insertar(2, "AINEs", 1);
        when(categoriaServicio.arbol()).thenReturn(arbolActivas);
        when(categoriaServicio.arbolCompleto()).thenReturn(arbolCompleto);
        when(categoriaServicio.listarActivas()).thenReturn(List.of(activa));
        when(categoriaServicio.listarTodas()).thenReturn(List.of(activa, inactiva));
    }

    @Test
    @DisplayName("El filtro predeterminado muestra solo categorías activas y se ofrece a administradores")
    void getCategorias_filtroPredeterminadoMuestraActivas() throws Exception {
        prepararArbolConCategoriaInactiva();

        mvc.perform(get("/categorias").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("estadoFiltro", "ACTIVAS"))
                .andExpect(model().attribute("totalCategorias", 1))
                .andExpect(content().string(containsString("id=\"estadoCategoria\"")))
                .andExpect(content().string(containsString("id=\"categoria-1\"")))
                .andExpect(content().string(not(containsString("id=\"categoria-2\""))));
    }

    @Test
    @DisplayName("El filtro de inactivas conserva antecesoras activas como contexto")
    void getCategorias_inactivasConservaAntecesorasDeContexto() throws Exception {
        prepararArbolConCategoriaInactiva();

        mvc.perform(get("/categorias").param("estado", "INACTIVAS")
                        .with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("estadoFiltro", "INACTIVAS"))
                .andExpect(model().attribute("totalCategorias", 1))
                .andExpect(content().string(containsString("id=\"categoria-1\"")))
                .andExpect(content().string(containsString("id=\"categoria-2\"")))
                .andExpect(content().string(containsString("Contexto")))
                .andExpect(content().string(containsString("action=\"/categorias/2/activar\"")))
                .andExpect(content().string(not(containsString("data-padre-id=\"2\""))))
                .andExpect(content().string(not(containsString("action=\"/categorias/1/desactivar\""))));
    }

    @Test
    @DisplayName("El filtro Todas muestra activas e inactivas y cuenta ambas")
    void getCategorias_todasMuestraAmbosEstados() throws Exception {
        prepararArbolConCategoriaInactiva();

        mvc.perform(get("/categorias").param("estado", "TODAS")
                        .with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("estadoFiltro", "TODAS"))
                .andExpect(model().attribute("totalCategorias", 2))
                .andExpect(content().string(containsString("id=\"categoria-1\"")))
                .andExpect(content().string(containsString("id=\"categoria-2\"")))
                .andExpect(content().string(containsString("action=\"/categorias/1/desactivar\"")))
                .andExpect(content().string(containsString("action=\"/categorias/2/activar\"")));
    }

    @Test
    @DisplayName("Un usuario de solo lectura no obtiene categorías inactivas aunque fuerce el filtro")
    void getCategorias_usuarioLecturaIgnoraFiltroInactivas() throws Exception {
        prepararArbolConCategoriaInactiva();

        mvc.perform(get("/categorias").param("estado", "INACTIVAS")
                        .with(user("vendedor").roles("VENDEDOR")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("estadoFiltro", "ACTIVAS"))
                .andExpect(model().attribute("totalCategorias", 1))
                .andExpect(content().string(not(containsString("id=\"estadoCategoria\""))))
                .andExpect(content().string(containsString("id=\"categoria-1\"")))
                .andExpect(content().string(not(containsString("id=\"categoria-2\""))));

        verify(categoriaServicio, never()).arbolCompleto();
        verify(categoriaServicio, never()).listarTodas();
    }

    @Test
    @DisplayName("POST /categorias/{id}/activar reactiva y redirige al filtro activo")
    void postActivarCategoria_reactivaYRedirige() throws Exception {
        mvc.perform(post("/categorias/2/activar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categorias?estado=ACTIVAS&resaltar=2"))
                .andExpect(flash().attributeExists("mensajeExito"));

        verify(categoriaServicio).activar(2);
    }

    @Test
    @DisplayName("POST /categorias/{id}/activar informa el error y vuelve a inactivas")
    void postActivarCategoria_conPadreInactivoInformaError() throws Exception {
        doThrow(new IllegalArgumentException("Primero debe activar la categoría padre"))
                .when(categoriaServicio).activar(2);

        mvc.perform(post("/categorias/2/activar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categorias?estado=INACTIVAS"))
                .andExpect(flash().attribute("mensajeError", "Primero debe activar la categoría padre"));
    }

    @Test
    @DisplayName("GET /categorias/nueva muestra formulario de creación")
    void getNuevaCategoriaMuestraFormulario() throws Exception {
        when(categoriaServicio.listarActivas()).thenReturn(List.of());

        mvc.perform(get("/categorias/nueva").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/formulario"))
                .andExpect(model().attributeExists("formulario", "padresDisponibles", "esEdicion"));
    }

    @Test
    @DisplayName("POST /categorias/nueva con datos válidos registra y redirige")
    void postNuevaCategoriaValidaRedirige() throws Exception {
        when(categoriaServicio.crear(anyString(), any())).thenReturn(10);

        mvc.perform(post("/categorias/nueva")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .param("nombre", "Antibióticos")
                        .param("idPadre", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categorias"))
                .andExpect(flash().attributeExists("mensajeExito"));

        verify(categoriaServicio).crear(eq("Antibióticos"), any());
    }

    @Test
    @DisplayName("POST /categorias/nueva con nombre vacío retorna formulario con errores")
    void postNuevaCategoriaVaciaRetornaErrores() throws Exception {
        mvc.perform(post("/categorias/nueva")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .param("nombre", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/formulario"))
                .andExpect(model().hasErrors());

        verify(categoriaServicio, never()).crear(anyString(), any());
    }

    @Test
    @DisplayName("Los formularios de categoría muestran la validación del nombre")
    void formulariosCategoria_muestranReglasDelNombre() throws Exception {
        when(categoriaServicio.listarActivas()).thenReturn(List.of());
        mvc.perform(get("/categorias/nueva").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "pattern=\"(?=.*\\p{L})(?!.*\\p{Nd}{4,}).+\"")))
                .andExpect(content().string(not(containsString("novalidate"))));

        prepararArbolConUnaCategoria();
        mvc.perform(get("/categorias").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "pattern=\"(?=.*\\p{L})(?!.*\\p{Nd}{4,}).+\"")));
    }

    @Test
    @DisplayName("Los errores de categoría padre se asignan al campo idPadre")
    void postNuevaCategoria_errorDePadre_mapeaCampoEnHtmlYAajax() throws Exception {
        doThrow(new ValidacionCategoriaException("idPadre", "La categoría padre seleccionada no existe"))
                .when(categoriaServicio).crear("Antibióticos", 99);

        mvc.perform(post("/categorias/nueva")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .param("nombre", "Antibióticos")
                        .param("idPadre", "99"))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/formulario"))
                .andExpect(model().attributeHasFieldErrors("formulario", "idPadre"))
                .andExpect(content().string(containsString("La categoría padre seleccionada no existe")));

        mvc.perform(post("/categorias/nueva")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("nombre", "Antibióticos")
                        .param("idPadre", "99"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.idPadre")
                        .value("La categoría padre seleccionada no existe"));
    }

    @Test
    @DisplayName("Los errores de categoría padre también se asignan al editar")
    void postEditarCategoria_errorDePadre_mapeaCampoEnHtmlYAajax() throws Exception {
        doThrow(new ValidacionCategoriaException("idPadre", "La categoría padre seleccionada no existe"))
                .when(categoriaServicio).actualizar(1, "Antibióticos", 99);
        prepararArbolConUnaCategoria();

        mvc.perform(post("/categorias/1/editar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .param("nombre", "Antibióticos")
                        .param("idPadre", "99"))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/formulario"))
                .andExpect(model().attributeHasFieldErrors("formulario", "idPadre"))
                .andExpect(content().string(containsString("La categoría padre seleccionada no existe")));

        mvc.perform(post("/categorias/1/editar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("nombre", "Antibióticos")
                        .param("idPadre", "99"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.idPadre")
                        .value("La categoría padre seleccionada no existe"));
    }

    @Test
    @DisplayName("GET /categorias/{id}/editar carga datos y excluye descendientes")
    void getEditarCargaDatos() throws Exception {
        Categoria c1 = new Categoria(1, "Analgésicos", null, true);
        Categoria c2 = new Categoria(2, "AINEs", 1, true);

        ArbolCategorias arbol = new ArbolCategorias();
        arbol.insertar(1, "Analgésicos", null);
        arbol.insertar(2, "AINEs", 1);

        when(categoriaServicio.buscarPorId(1)).thenReturn(Optional.of(c1));
        when(categoriaServicio.arbol()).thenReturn(arbol);
        when(categoriaServicio.listarActivas()).thenReturn(List.of(c1, c2));

        mvc.perform(get("/categorias/1/editar").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/formulario"))
                .andExpect(model().attribute("categoriaId", 1))
                .andExpect(model().attribute("esEdicion", true));
    }

    @Test
    @DisplayName("POST /categorias/{id}/desactivar desactiva y redirige")
    void postDesactivarRedirige() throws Exception {
        mvc.perform(post("/categorias/1/desactivar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categorias"))
                .andExpect(flash().attributeExists("mensajeExito"));

        verify(categoriaServicio).desactivar(1);
    }

    @Test
    @DisplayName("POST /categorias/nueva via AJAX válido retorna 200 JSON y guarda aviso flash")
    void postNuevaCategoriaAjaxValida_retornaOkJsonYGuardaAvisoFlash() throws Exception {
        when(categoriaServicio.crear(anyString(), any())).thenReturn(10);

        mvc.perform(post("/categorias/nueva")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("nombre", "Antibióticos")
                        .param("idPadre", ""))
                .andExpect(status().isOk())
                .andExpect(flash().attribute("mensaje", "Categoría 'Antibióticos' registrada exitosamente."))
                .andExpect(flash().attribute("mensajeExito", "Categoría 'Antibióticos' registrada exitosamente."));

        verify(categoriaServicio).crear(eq("Antibióticos"), any());
    }

    @Test
    @DisplayName("POST /categorias/{id}/editar via AJAX válido retorna 200 JSON y guarda aviso flash")
    void postEditarCategoriaAjaxValida_retornaOkJsonYGuardaAvisoFlash() throws Exception {
        mvc.perform(post("/categorias/1/editar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("nombre", "Analgésicos y Antipiréticos")
                        .param("idPadre", ""))
                .andExpect(status().isOk())
                .andExpect(flash().attribute("mensaje", "Categoría 'Analgésicos y Antipiréticos' actualizada correctamente."))
                .andExpect(flash().attribute("mensajeExito", "Categoría 'Analgésicos y Antipiréticos' actualizada correctamente."));

        verify(categoriaServicio).actualizar(eq(1), eq("Analgésicos y Antipiréticos"), any());
    }

    @Test
    @DisplayName("POST /categorias/nueva via AJAX inválido y con error de negocio retorna 400 JSON")
    void postNuevaCategoriaAjax_invalidoYErrorNegocio_retorna400Json() throws Exception {
        mvc.perform(post("/categorias/nueva")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("nombre", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").exists());

        when(categoriaServicio.crear(anyString(), any()))
                .thenThrow(new IllegalArgumentException("Ya existe la categoría"));

        mvc.perform(post("/categorias/nueva")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .header("Accept", "application/json")
                        .param("nombre", "Analgésicos"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").value("Ya existe la categoría"));

        mvc.perform(post("/categorias/nueva")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .param("nombre", "Analgésicos"))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/formulario"))
                .andExpect(model().attribute("errorNegocio", "Ya existe la categoría"));
    }

    @Test
    @DisplayName("GET /categorias/{id}/editar inexistente redirige con mensajeError")
    void getEditarInexistente_redirigeConMensajeError() throws Exception {
        when(categoriaServicio.buscarPorId(99)).thenReturn(Optional.empty());

        mvc.perform(get("/categorias/99/editar").with(user("admin").roles("ADMINISTRADOR")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categorias"))
                .andExpect(flash().attribute("mensajeError", "Categoría no encontrada con ID: 99"));
    }

    @Test
    @DisplayName("POST /categorias/{id}/editar en HTML válido, inválido y con error de negocio en HTML y AJAX")
    void postEditarCategoria_todosLosFlujos() throws Exception {
        prepararArbolConUnaCategoria();

        mvc.perform(post("/categorias/1/editar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .param("nombre", "Analgésicos Editado"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categorias"))
                .andExpect(flash().attributeExists("mensajeExito"));

        mvc.perform(post("/categorias/1/editar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .param("nombre", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/formulario"))
                .andExpect(model().hasErrors())
                .andExpect(model().attribute("esEdicion", true));

        mvc.perform(post("/categorias/1/editar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("nombre", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").exists());

        doThrow(new IllegalArgumentException("Ciclo detectado"))
                .when(categoriaServicio).actualizar(eq(1), eq("Analgésicos"), any());

        mvc.perform(post("/categorias/1/editar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("nombre", "Analgésicos"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").value("Ciclo detectado"));

        mvc.perform(post("/categorias/1/editar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf())
                        .param("nombre", "Analgésicos"))
                .andExpect(status().isOk())
                .andExpect(view().name("categorias/formulario"))
                .andExpect(model().attribute("errorNegocio", "Ciclo detectado"));
    }

    @Test
    @DisplayName("POST /categorias/{id}/desactivar con error de negocio redirige con mensajeError")
    void postDesactivar_conErrorNegocio_redirigeConMensajeError() throws Exception {
        doThrow(new IllegalStateException("Tiene subcategorías activas"))
                .when(categoriaServicio).desactivar(1);

        mvc.perform(post("/categorias/1/desactivar")
                        .with(user("admin").roles("ADMINISTRADOR"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/categorias"))
                .andExpect(flash().attribute("mensajeError", "Tiene subcategorías activas"));
    }
}
