package com.farmacia.controller;

import com.farmacia.dto.CategoriaFormulario;
import com.farmacia.estructuras.ArbolCategorias;
import com.farmacia.exception.ValidacionCategoriaException;
import com.farmacia.model.Categoria;
import com.farmacia.service.CategoriaServicio;
import com.farmacia.util.AvisoFlash;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Controlador web para la visualización del árbol y administración de categorías taxonómicas.
 */
@Controller
@RequestMapping("/categorias")
public class CategoriaControlador {

    private final CategoriaServicio categoriaServicio;

    public CategoriaControlador(CategoriaServicio categoriaServicio) {
        this.categoriaServicio = categoriaServicio;
    }

    @GetMapping
    public String arbol(
            @RequestParam(value = "resaltar", required = false) Integer resaltar,
            @RequestParam(value = "estado", required = false) String estado,
            Authentication autenticacion,
            Model model) {
        boolean puedeGestionar = esAdministrador(autenticacion);
        String estadoFiltro = puedeGestionar ? normalizarEstadoFiltro(estado) : "ACTIVAS";
        ArbolCategorias arbol = categoriaServicio.arbol();
        List<Categoria> activas = categoriaServicio.listarActivas();

        VistaArbolFiltrado vista = construirVistaFiltrada(
                puedeGestionar, estadoFiltro, arbol, activas);
        Map<Integer, Integer> stockPorRama = new java.util.HashMap<>();
        Map<Integer, Integer> alertasPorRama = new java.util.HashMap<>();
        cargarMetricasPorRama(activas, stockPorRama, alertasPorRama);

        model.addAttribute("arbol", arbol);
        model.addAttribute("arbolVisible", vista.arbolVisible());
        model.addAttribute("categorias", vista.coincidentes());
        model.addAttribute("stockPorRama", stockPorRama);
        model.addAttribute("alertasPorRama", alertasPorRama);
        model.addAttribute("estadoCategoriaPorId", vista.estadosPorId());
        model.addAttribute("idsContexto", vista.idsContexto());
        model.addAttribute("estadoFiltro", estadoFiltro);
        model.addAttribute("totalCategorias", vista.coincidentes().size());
        model.addAttribute("raices", vista.arbolVisible().raices());
        model.addAttribute("categoriaResaltada", resaltar);
        return "categorias/arbol";
    }

    private boolean esAdministrador(Authentication autenticacion) {
        return autenticacion.getAuthorities().stream()
                .anyMatch(autoridad -> autoridad.getAuthority().equals("ROLE_ADMINISTRADOR"));
    }

    private VistaArbolFiltrado construirVistaFiltrada(
            boolean puedeGestionar,
            String estadoFiltro,
            ArbolCategorias arbolActivas,
            List<Categoria> activas) {
        Map<Integer, Boolean> estadosPorId = new LinkedHashMap<>();
        if (!puedeGestionar || "ACTIVAS".equals(estadoFiltro)) {
            if (puedeGestionar) {
                activas.forEach(c -> estadosPorId.put(c.idCategoria(), true));
            }
            return new VistaArbolFiltrado(arbolActivas, activas, Set.of(), estadosPorId);
        }

        List<Categoria> todas = categoriaServicio.listarTodas();
        ArbolCategorias arbolCompleto = categoriaServicio.arbolCompleto();
        todas.forEach(c -> estadosPorId.put(c.idCategoria(), c.activo()));
        List<Categoria> coincidentes = todas.stream()
                .filter(c -> "TODAS".equals(estadoFiltro) || !c.activo())
                .toList();

        Set<Integer> idsVisibles = new LinkedHashSet<>();
        Set<Integer> idsContexto = new LinkedHashSet<>();
        recolectarRutasVisibles(arbolCompleto, coincidentes, "INACTIVAS".equals(estadoFiltro),
                idsVisibles, idsContexto);
        ArbolCategorias arbolVisible = construirSubarbol(arbolCompleto, idsVisibles);
        return new VistaArbolFiltrado(arbolVisible, coincidentes, Set.copyOf(idsContexto), estadosPorId);
    }

    private void recolectarRutasVisibles(
            ArbolCategorias arbolCompleto,
            List<Categoria> coincidentes,
            boolean marcarContexto,
            Set<Integer> idsVisibles,
            Set<Integer> idsContexto) {
        for (Categoria categoria : coincidentes) {
            List<ArbolCategorias.Nodo> ruta = arbolCompleto.ruta(categoria.idCategoria());
            for (int i = 0; i < ruta.size(); i++) {
                Integer idRuta = ruta.get(i).id();
                idsVisibles.add(idRuta);
                if (marcarContexto && i < ruta.size() - 1) {
                    idsContexto.add(idRuta);
                }
            }
        }
    }

    private ArbolCategorias construirSubarbol(ArbolCategorias arbolCompleto, Set<Integer> idsVisibles) {
        ArbolCategorias subarbol = new ArbolCategorias();
        for (ArbolCategorias.Nodo nodo : arbolCompleto.recorrerEnProfundidad()) {
            if (idsVisibles.contains(nodo.id())) {
                subarbol.insertar(nodo.id(), nodo.nombre(), nodo.idPadre());
            }
        }
        return subarbol;
    }

    private void cargarMetricasPorRama(
            List<Categoria> activas,
            Map<Integer, Integer> stockPorRama,
            Map<Integer, Integer> alertasPorRama) {
        for (Categoria categoria : activas) {
            stockPorRama.put(categoria.idCategoria(), categoriaServicio.stockPorRama(categoria.idCategoria()));
            alertasPorRama.put(categoria.idCategoria(), categoriaServicio.alertasPorRama(categoria.idCategoria()));
        }
    }

    private record VistaArbolFiltrado(
            ArbolCategorias arbolVisible,
            List<Categoria> coincidentes,
            Set<Integer> idsContexto,
            Map<Integer, Boolean> estadosPorId) {
    }

    private String normalizarEstadoFiltro(String estado) {
        if (estado == null) {
            return "ACTIVAS";
        }
        return switch (estado.strip().toUpperCase(java.util.Locale.ROOT)) {
            case "INACTIVAS" -> "INACTIVAS";
            case "TODAS" -> "TODAS";
            default -> "ACTIVAS";
        };
    }

    @GetMapping("/nueva")
    public String nuevaCategoriaForm(Model model) {
        model.addAttribute("formulario", CategoriaFormulario.vacio());
        model.addAttribute("padresDisponibles", categoriaServicio.listarActivas());
        model.addAttribute("esEdicion", false);
        return "categorias/formulario";
    }

    @PostMapping({"", "/nueva"})
    public Object guardarCategoria(
            @Valid @ModelAttribute("formulario") CategoriaFormulario formulario,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes,
            Model model,
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {

        boolean esAjax = "XMLHttpRequest".equalsIgnoreCase(requestedWith)
                || (accept != null && accept.contains("application/json"));

        if (bindingResult.hasErrors()) {
            if (esAjax) {
                Map<String, String> errores = new LinkedHashMap<>();
                for (FieldError err : bindingResult.getFieldErrors()) {
                    errores.putIfAbsent(err.getField(), err.getDefaultMessage());
                }
                return ResponseEntity.badRequest().body(Map.of("errores", errores));
            }
            model.addAttribute("padresDisponibles", categoriaServicio.listarActivas());
            model.addAttribute("esEdicion", false);
            return "categorias/formulario";
        }

        try {
            Integer nuevoId = categoriaServicio.crear(formulario.nombre(), formulario.idPadre());
            if (esAjax) {
                AvisoFlash.guardar(request, response, "/categorias", "Categoría '" + formulario.nombre() + "' registrada exitosamente.");
                return ResponseEntity.ok(Map.of("ok", true, "url", "/categorias?resaltar=" + nuevoId, "id", nuevoId));
            }
            redirectAttributes.addFlashAttribute("mensajeExito", "Categoría '" + formulario.nombre() + "' registrada exitosamente.");
            return "redirect:/categorias";
        } catch (ValidacionCategoriaException e) {
            bindingResult.rejectValue(e.getCampo(), "categoria.invalida", e.getMessage());
            if (esAjax) {
                return ResponseEntity.badRequest().body(Map.of("errores", Map.of(e.getCampo(), e.getMessage())));
            }
            model.addAttribute("padresDisponibles", categoriaServicio.listarActivas());
            model.addAttribute("esEdicion", false);
            return "categorias/formulario";
        } catch (IllegalArgumentException e) {
            if (esAjax) {
                return ResponseEntity.badRequest().body(Map.of("errores", Map.of("nombre", e.getMessage())));
            }
            model.addAttribute("padresDisponibles", categoriaServicio.listarActivas());
            model.addAttribute("esEdicion", false);
            model.addAttribute("errorNegocio", e.getMessage());
            return "categorias/formulario";
        }
    }

    @GetMapping("/{id}/editar")
    public String editarCategoriaForm(@PathVariable Integer id, Model model, RedirectAttributes redirectAttributes) {
        Optional<Categoria> optCategoria = categoriaServicio.buscarPorId(id);
        if (optCategoria.isEmpty()) {
            redirectAttributes.addFlashAttribute("mensajeError", "Categoría no encontrada con ID: " + id);
            return "redirect:/categorias";
        }

        Categoria categoria = optCategoria.get();
        CategoriaFormulario formulario = new CategoriaFormulario(categoria.nombre(), categoria.idPadre());

        // Para evitar ciclos en la UI, filtramos el nodo actual y sus descendientes de la lista de padres disponibles
        ArbolCategorias arbol = categoriaServicio.arbol();
        List<Integer> idsExcluidos = arbol.contiene(id) ? arbol.descendientesIds(id) : List.of(id);

        List<Categoria> padresPermitidos = categoriaServicio.listarActivas().stream()
                .filter(c -> !idsExcluidos.contains(c.idCategoria()))
                .toList();

        model.addAttribute("formulario", formulario);
        model.addAttribute("categoriaId", id);
        model.addAttribute("padresDisponibles", padresPermitidos);
        model.addAttribute("esEdicion", true);
        return "categorias/formulario";
    }

    @PostMapping("/{id}/editar")
    public Object actualizarCategoria(
            @PathVariable Integer id,
            @Valid @ModelAttribute("formulario") CategoriaFormulario formulario,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes,
            Model model,
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {

        boolean esAjax = "XMLHttpRequest".equalsIgnoreCase(requestedWith)
                || (accept != null && accept.contains("application/json"));

        if (bindingResult.hasErrors()) {
            if (esAjax) {
                Map<String, String> errores = new LinkedHashMap<>();
                for (FieldError err : bindingResult.getFieldErrors()) {
                    errores.putIfAbsent(err.getField(), err.getDefaultMessage());
                }
                return ResponseEntity.badRequest().body(Map.of("errores", errores));
            }
            prepararModeloEdicion(id, model);
            return "categorias/formulario";
        }

        try {
            categoriaServicio.actualizar(id, formulario.nombre(), formulario.idPadre());
            if (esAjax) {
                AvisoFlash.guardar(request, response, "/categorias", "Categoría '" + formulario.nombre() + "' actualizada correctamente.");
                return ResponseEntity.ok(Map.of("ok", true, "url", "/categorias?resaltar=" + id, "id", id));
            }
            redirectAttributes.addFlashAttribute("mensajeExito", "Categoría '" + formulario.nombre() + "' actualizada correctamente.");
            return "redirect:/categorias";
        } catch (ValidacionCategoriaException e) {
            bindingResult.rejectValue(e.getCampo(), "categoria.invalida", e.getMessage());
            if (esAjax) {
                return ResponseEntity.badRequest().body(Map.of("errores", Map.of(e.getCampo(), e.getMessage())));
            }
            prepararModeloEdicion(id, model);
            return "categorias/formulario";
        } catch (IllegalArgumentException e) {
            if (esAjax) {
                return ResponseEntity.badRequest().body(Map.of("errores", Map.of("nombre", e.getMessage())));
            }
            prepararModeloEdicion(id, model);
            model.addAttribute("errorNegocio", e.getMessage());
            return "categorias/formulario";
        }
    }

    @PostMapping("/{id}/desactivar")
    public String desactivarCategoria(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        try {
            categoriaServicio.desactivar(id);
            redirectAttributes.addFlashAttribute("mensajeExito", "Categoría desactivada exitosamente.");
        } catch (IllegalStateException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("mensajeError", e.getMessage());
        }
        return "redirect:/categorias";
    }

    @PostMapping("/{id}/activar")
    public String activarCategoria(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        try {
            categoriaServicio.activar(id);
            redirectAttributes.addFlashAttribute("mensajeExito", "Categoría activada exitosamente.");
            return "redirect:/categorias?estado=ACTIVAS&resaltar=" + id;
        } catch (IllegalStateException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("mensajeError", e.getMessage());
            return "redirect:/categorias?estado=INACTIVAS";
        }
    }

    private void prepararModeloEdicion(Integer id, Model model) {
        ArbolCategorias arbol = categoriaServicio.arbol();
        List<Integer> idsExcluidos = arbol.contiene(id) ? arbol.descendientesIds(id) : List.of(id);
        List<Categoria> padresPermitidos = categoriaServicio.listarActivas().stream()
                .filter(c -> !idsExcluidos.contains(c.idCategoria()))
                .toList();

        model.addAttribute("categoriaId", id);
        model.addAttribute("padresDisponibles", padresPermitidos);
        model.addAttribute("esEdicion", true);
    }
}
