package com.farmacia.controller;

import com.farmacia.dto.ProveedorFormulario;
import com.farmacia.exception.ValidacionContactoException;
import com.farmacia.exception.ValidacionProveedorException;
import com.farmacia.model.Proveedor;
import com.farmacia.service.ProveedorServicio;
import com.farmacia.util.RespuestaFormularioAjax;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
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
@RequestMapping("/proveedores")
public class ProveedorControlador {

    private final ProveedorServicio servicio;

    public ProveedorControlador(ProveedorServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public String listar(
            @RequestParam(name = "buscar", defaultValue = "") String buscar,
            @RequestParam(name = "activo", defaultValue = "true") boolean activo,
            Model model,
            Authentication autenticacion) {

        boolean puedeGestionarProveedores = autenticacion.getAuthorities().stream()
                .anyMatch(autoridad -> autoridad.getAuthority().equals("ROLE_ADMINISTRADOR")
                        || autoridad.getAuthority().equals("ROLE_COMPRAS"));

        model.addAttribute(
                "proveedores",
                servicio.buscarPorEstado(buscar, activo));
        model.addAttribute("buscar", buscar);
        model.addAttribute("activo", activo);
        model.addAttribute(
                "puedeGestionarProveedores",
                puedeGestionarProveedores);

        return "proveedores/listado";
    }

    @GetMapping("/nuevo")
    public String nuevo(Model model) {
        model.addAttribute(
                "formulario",
                new ProveedorFormulario("", "", "", "", ""));

        return "proveedores/formulario";
    }

    @PostMapping
    public Object guardar(
            @Valid @ModelAttribute("formulario") ProveedorFormulario formulario,
            BindingResult resultado,
            RedirectAttributes redireccion,
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {
        return procesarProveedor(null, formulario, resultado, redireccion, request, response,
                RespuestaFormularioAjax.esAjax(requestedWith, accept));
    }

    @GetMapping("/{id}/editar")
    public String editar(@PathVariable("id") Integer id, Model model) {
        Proveedor proveedor = servicio.buscarPorId(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Proveedor no encontrado"));

        ProveedorFormulario formulario = new ProveedorFormulario(
                proveedor.ruc(),
                proveedor.razonSocial(),
                proveedor.telefono(),
                proveedor.correo(),
                proveedor.direccion());

        model.addAttribute("formulario", formulario);
        model.addAttribute("idProveedor", id);

        return "proveedores/formulario";
    }

    @PostMapping("/{id}/editar")
    public Object actualizar(
            @PathVariable("id") Integer id,
            @Valid @ModelAttribute("formulario") ProveedorFormulario formulario,
            BindingResult resultado,
            Model model,
            RedirectAttributes redireccion,
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {
        servicio.buscarPorId(id).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Proveedor no encontrado"));
        model.addAttribute("idProveedor", id);
        return procesarProveedor(id, formulario, resultado, redireccion, request, response,
                RespuestaFormularioAjax.esAjax(requestedWith, accept));
    }

    private Object procesarProveedor(
            Integer id,
            ProveedorFormulario formulario,
            BindingResult resultado,
            RedirectAttributes redireccion,
            HttpServletRequest request,
            HttpServletResponse response,
            boolean esAjax) {
        if (resultado.hasErrors()) {
            return esAjax ? RespuestaFormularioAjax.erroresValidacion(resultado) : "proveedores/formulario";
        }
        try {
            String mensaje = persistirProveedor(id, formulario);
            if (esAjax) {
                return RespuestaFormularioAjax.exito(request, response, "/proveedores", mensaje);
            }
            redireccion.addFlashAttribute("mensaje", mensaje);
            return "redirect:/proveedores";
        } catch (ValidacionContactoException | ValidacionProveedorException | DuplicateKeyException excepcion) {
            return manejarErrorProveedor(excepcion, esAjax, resultado);
        }
    }

    private String persistirProveedor(Integer id, ProveedorFormulario formulario) {
        if (id == null) {
            servicio.guardar(formulario);
            return "Proveedor registrado correctamente.";
        }
        if (!servicio.actualizar(id, formulario)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Proveedor no encontrado");
        }
        return "Cambios del proveedor guardados correctamente.";
    }

    private Object manejarErrorProveedor(RuntimeException excepcion, boolean esAjax, BindingResult resultado) {
        if (excepcion instanceof ValidacionContactoException contactoEx) {
            if (esAjax) {
                return RespuestaFormularioAjax.errores(contactoEx.getErroresPorCampo());
            }
            contactoEx.getErroresPorCampo().forEach((campo, msg) ->
                    resultado.rejectValue(campo, campo + ".duplicado", msg));
            return "proveedores/formulario";
        }
        if (excepcion instanceof ValidacionProveedorException proveedorEx) {
            return responderErrorValidacion(esAjax, resultado, proveedorEx);
        }
        if (esAjax) {
            return RespuestaFormularioAjax.errorCampo("ruc", "Ya existe un proveedor con este RUC");
        }
        resultado.rejectValue("ruc", "ruc.duplicado", "Ya existe un proveedor con este RUC");
        return "proveedores/formulario";
    }

    @PostMapping("/{id}/desactivar")
    public String desactivar(@PathVariable("id") Integer id) {
        boolean desactivado = servicio.desactivar(id);

        if (!desactivado) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Proveedor no encontrado");
        }

        return "redirect:/proveedores";
    }

    @PostMapping("/{id}/activar")
    public String activar(@PathVariable("id") Integer id) {
        boolean activado = servicio.activar(id);

        if (!activado) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Proveedor no encontrado");
        }

        return "redirect:/proveedores";
    }

    private Object responderErrorValidacion(
            boolean esAjax,
            BindingResult resultado,
            ValidacionProveedorException excepcion) {
        if (esAjax) {
            return RespuestaFormularioAjax.errorCampo(excepcion.getCampo(), excepcion.getMessage());
        }
        resultado.rejectValue(excepcion.getCampo(), excepcion.getCampo() + ".invalido",
                excepcion.getMessage());
        return "proveedores/formulario";
    }
}
