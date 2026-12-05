package com.farmacia.controller;

import com.farmacia.dto.ClienteFormulario;
import com.farmacia.exception.ClienteConVentasException;
import com.farmacia.exception.ValidacionClienteException;
import com.farmacia.exception.ValidacionContactoException;
import com.farmacia.model.Cliente;
import com.farmacia.model.ClienteResumenVista;
import com.farmacia.service.ClienteServicio;
import com.farmacia.util.RespuestaFormularioAjax;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/clientes")
public class ClienteWebControlador {
    private final ClienteServicio servicio;

    public ClienteWebControlador(ClienteServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public String listar(@RequestParam(name = "buscar", defaultValue = "") String buscar, Model model) {
        String criterio = buscar.strip();
        List<ClienteResumenVista> clientes = servicio.listar(criterio);
        model.addAttribute("clientes", clientes);
        model.addAttribute("buscar", criterio);
        return "clientes/listado";
    }

    @GetMapping("/nuevo")
    public String nuevo(Model model) {
        model.addAttribute("formulario", new ClienteFormulario("DNI", "", "", "", ""));
        model.addAttribute("idCliente", null);
        return "clientes/formulario";
    }

    @PostMapping
    public Object guardar(@Valid @ModelAttribute("formulario") ClienteFormulario formulario,
            BindingResult resultado, Model model, RedirectAttributes redireccion,
            HttpServletRequest request, HttpServletResponse response,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {
        return procesarCliente(null, formulario, resultado, model, redireccion,
                request, response, RespuestaFormularioAjax.esAjax(requestedWith, accept));
    }

    @GetMapping("/{idCliente}/editar")
    public String editar(@PathVariable Integer idCliente, Model model) {
        Cliente cliente = servicio.buscarPorId(idCliente).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Cliente no encontrado"));
        model.addAttribute("idCliente", idCliente);
        model.addAttribute("formulario", new ClienteFormulario(cliente.tipoDocumento(), cliente.numeroDocumento(),
                cliente.nombreCompleto(), cliente.telefono(), cliente.correo()));
        return "clientes/formulario";
    }

    @PostMapping("/{idCliente}/editar")
    public Object actualizar(@PathVariable Integer idCliente,
            @Valid @ModelAttribute("formulario") ClienteFormulario formulario,
            BindingResult resultado, Model model, RedirectAttributes redireccion,
            HttpServletRequest request, HttpServletResponse response,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {
        return procesarCliente(idCliente, formulario, resultado, model, redireccion,
                request, response, RespuestaFormularioAjax.esAjax(requestedWith, accept));
    }

    @PostMapping("/{idCliente}/eliminar")
    public String eliminar(@PathVariable Integer idCliente, RedirectAttributes redireccion) {
        try {
            if (servicio.eliminar(idCliente)) {
                redireccion.addFlashAttribute("mensaje", "Cliente eliminado correctamente.");
            } else {
                redireccion.addFlashAttribute("error", "El cliente no existe o ya fue eliminado.");
            }
        } catch (ClienteConVentasException excepcion) {
            redireccion.addFlashAttribute("error", excepcion.getMessage());
        }
        return "redirect:/clientes";
    }

    private Object procesarCliente(Integer idCliente, ClienteFormulario formulario,
            BindingResult resultado, Model model, RedirectAttributes redireccion,
            HttpServletRequest request, HttpServletResponse response, boolean esAjax) {
        if (resultado.hasErrors()) {
            return vistaOErroresAjax(esAjax, resultado, model, idCliente);
        }
        try {
            String mensaje = persistirCliente(idCliente, formulario);
            if (esAjax) {
                return RespuestaFormularioAjax.exito(request, response, "/clientes", mensaje);
            }
            redireccion.addFlashAttribute("mensaje", mensaje);
            return "redirect:/clientes";
        } catch (ValidacionContactoException | DuplicateKeyException | IllegalArgumentException excepcion) {
            return manejarErrorCliente(excepcion, esAjax, resultado, model, idCliente);
        }
    }

    private String persistirCliente(Integer idCliente, ClienteFormulario formulario) {
        if (idCliente == null) {
            servicio.guardar(formulario);
            return "Cliente registrado correctamente.";
        }
        if (!servicio.actualizar(idCliente, formulario)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Cliente no encontrado");
        }
        return "Cambios del cliente guardados correctamente.";
    }

    private Object vistaOErroresAjax(boolean esAjax, BindingResult resultado, Model model, Integer idCliente) {
        if (esAjax) {
            return RespuestaFormularioAjax.erroresValidacion(resultado);
        }
        model.addAttribute("idCliente", idCliente);
        return "clientes/formulario";
    }

    private Object manejarErrorCliente(RuntimeException excepcion, boolean esAjax,
            BindingResult resultado, Model model, Integer idCliente) {
        if (excepcion instanceof ValidacionContactoException contactoEx) {
            if (esAjax) {
                return RespuestaFormularioAjax.errores(contactoEx.getErroresPorCampo());
            }
            contactoEx.getErroresPorCampo().forEach((campo, msg) ->
                    resultado.rejectValue(campo, campo + ".duplicado", msg));
        } else if (excepcion instanceof ValidacionClienteException clienteEx) {
            if (esAjax) {
                return RespuestaFormularioAjax.errorCampo(clienteEx.getCampo(), clienteEx.getMessage());
            }
            resultado.rejectValue(clienteEx.getCampo(), clienteEx.getCampo() + ".invalido",
                    clienteEx.getMessage());
        } else {
            if (esAjax) {
                return RespuestaFormularioAjax.errorGlobalYCampo(excepcion.getMessage(),
                        "numeroDocumento", "Ya existe un cliente con este documento");
            }
            resultado.reject("cliente.invalido", excepcion.getMessage());
        }
        model.addAttribute("idCliente", idCliente);
        return "clientes/formulario";
    }
}
