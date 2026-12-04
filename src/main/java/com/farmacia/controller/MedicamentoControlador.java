package com.farmacia.controller;

import com.farmacia.dto.MedicamentoFormulario;
import com.farmacia.estructuras.ArbolCategorias;
import com.farmacia.model.Medicamento;
import com.farmacia.service.CategoriaServicio;
import com.farmacia.service.MedicamentoServicio;
import com.farmacia.util.RespuestaFormularioAjax;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/medicamentos")
public class MedicamentoControlador {

    private final MedicamentoServicio servicio;
    private final CategoriaServicio categoriaServicio;

    public MedicamentoControlador(MedicamentoServicio servicio, CategoriaServicio categoriaServicio) {
        this.servicio = servicio;
        this.categoriaServicio = categoriaServicio;
    }

    @GetMapping
    public String listar(
            @RequestParam(name = "buscar", defaultValue = "") String buscar,
            @RequestParam(name = "activo", defaultValue = "true") boolean activo,
            @RequestParam(name = "categoria", required = false) Integer categoriaId,
            Model model,
            Authentication autenticacion) {

        List<Medicamento> medicamentos;
        if (categoriaId != null) {
            ArbolCategorias arbol = categoriaServicio.arbol();
            List<Integer> idsRama = arbol.contiene(categoriaId)
                    ? arbol.descendientesIds(categoriaId)
                    : List.of(categoriaId);
            medicamentos = servicio.buscarActivosPorCategorias(buscar, idsRama);
            categoriaServicio.buscarPorId(categoriaId)
                    .ifPresent(cat -> model.addAttribute("categoriaSeleccionada", cat));
        } else {
            medicamentos = servicio.buscarPorEstado(buscar, activo);
        }

        if (!model.containsAttribute("formulario")) {
            model.addAttribute(
                    "formulario",
                    new MedicamentoFormulario("", "", "", "", "CAJA", null, 5, null));
        }

        model.addAttribute("medicamentos", medicamentos);
        model.addAttribute("buscar", buscar);
        model.addAttribute("activo", activo);
        model.addAttribute("categoriaId", categoriaId);
        model.addAttribute("categorias", categoriaServicio.listarActivas());
        return "medicamentos/listado";
    }

    @GetMapping("/nuevo")
    public String nuevo(RedirectAttributes redireccion) {
        redireccion.addFlashAttribute("abrirModal", "crear");
        return "redirect:/medicamentos";
    }

    @PostMapping
    public Object guardar(
            @Valid @ModelAttribute("formulario") MedicamentoFormulario formulario,
            BindingResult resultado,
            RedirectAttributes redireccion,
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {
        boolean esAjax = RespuestaFormularioAjax.esAjax(requestedWith, accept);
        if (resultado.hasErrors()) {
            return responderErrorValidacion(esAjax, resultado, formulario, redireccion, null, "crear", null);
        }
        try {
            servicio.guardar(formulario);
            return responderExito(esAjax, request, response, redireccion, "Medicamento registrado correctamente.");
        } catch (DuplicateKeyException excepcion) {
            return responderDuplicado(esAjax, resultado, formulario, redireccion, null, "crear", null);
        }
    }

    @GetMapping("/{id}/editar")
    public String editar(@PathVariable("id") Integer id, RedirectAttributes redireccion) {
        Medicamento medicamento = servicio.buscarPorId(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Medicamento no encontrado"));

        MedicamentoFormulario formulario = new MedicamentoFormulario(
                medicamento.codigo(),
                medicamento.nombre(),
                medicamento.concentracion(),
                medicamento.presentacion(),
                medicamento.unidadControl(),
                medicamento.precioVenta(),
                medicamento.stockMinimo(),
                medicamento.idCategoria());

        redireccion.addFlashAttribute("formulario", formulario);
        redireccion.addFlashAttribute("idMedicamentoEditar", id);
        redireccion.addFlashAttribute("tituloModalEditar", "Editar " + medicamento.nombre());
        redireccion.addFlashAttribute("abrirModal", "editar");
        return "redirect:/medicamentos";
    }

    @PostMapping("/{id}/editar")
    public Object actualizar(
            @PathVariable("id") Integer id,
            @Valid @ModelAttribute("formulario") MedicamentoFormulario formulario,
            BindingResult resultado,
            RedirectAttributes redireccion,
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {
        boolean esAjax = RespuestaFormularioAjax.esAjax(requestedWith, accept);
        Medicamento existente = servicio.buscarPorId(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Medicamento no encontrado"));
        String titulo = "Editar " + existente.nombre();

        if (resultado.hasErrors()) {
            return responderErrorValidacion(esAjax, resultado, formulario, redireccion, id, "editar", titulo);
        }
        try {
            if (!servicio.actualizar(id, formulario)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Medicamento no encontrado");
            }
            return responderExito(esAjax, request, response, redireccion,
                    "Cambios del medicamento guardados correctamente.");
        } catch (DuplicateKeyException excepcion) {
            return responderDuplicado(esAjax, resultado, formulario, redireccion, id, "editar", titulo);
        }
    }

    private Object responderExito(boolean esAjax, HttpServletRequest request, HttpServletResponse response,
            RedirectAttributes redireccion, String mensaje) {
        if (esAjax) {
            return RespuestaFormularioAjax.exito(request, response, "/medicamentos", mensaje);
        }
        redireccion.addFlashAttribute("mensaje", mensaje);
        return "redirect:/medicamentos";
    }

    private Object responderDuplicado(boolean esAjax, BindingResult resultado, MedicamentoFormulario formulario,
            RedirectAttributes redireccion, Integer idEditar, String modal, String tituloModal) {
        if (esAjax) {
            return RespuestaFormularioAjax.errorCampo("codigo", "Ya existe un medicamento con este código");
        }
        resultado.rejectValue("codigo", "codigo.duplicado", "Ya existe un medicamento con este código");
        return redirigirConErrores(resultado, formulario, redireccion, idEditar, modal, tituloModal);
    }

    private Object responderErrorValidacion(boolean esAjax, BindingResult resultado, MedicamentoFormulario formulario,
            RedirectAttributes redireccion, Integer idEditar, String modal, String tituloModal) {
        if (esAjax) {
            return RespuestaFormularioAjax.erroresValidacion(resultado);
        }
        return redirigirConErrores(resultado, formulario, redireccion, idEditar, modal, tituloModal);
    }

    private String redirigirConErrores(BindingResult resultado, MedicamentoFormulario formulario,
            RedirectAttributes redireccion, Integer idEditar, String modal, String tituloModal) {
        redireccion.addFlashAttribute("org.springframework.validation.BindingResult.formulario", resultado);
        redireccion.addFlashAttribute("formulario", formulario);
        if (idEditar != null) {
            redireccion.addFlashAttribute("idMedicamentoEditar", idEditar);
            redireccion.addFlashAttribute("tituloModalEditar", tituloModal);
        }
        redireccion.addFlashAttribute("abrirModal", modal);
        return "redirect:/medicamentos";
    }

    @PostMapping("/{id}/desactivar")
    public String desactivar(@PathVariable("id") Integer id, RedirectAttributes redireccion) {
        boolean desactivado = servicio.desactivar(id);

        if (!desactivado) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Medicamento no encontrado");
        }

        redireccion.addFlashAttribute("mensaje", "Medicamento desactivado correctamente.");
        return "redirect:/medicamentos";
    }

    @PostMapping("/{id}/activar")
    public String activar(@PathVariable("id") Integer id, RedirectAttributes redireccion) {
        boolean activado = servicio.activar(id);

        if (!activado) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Medicamento no encontrado");
        }

        redireccion.addFlashAttribute("mensaje", "Medicamento activado correctamente.");
        return "redirect:/medicamentos";
    }
}