package com.farmacia.controller;

import com.farmacia.dto.ExistenciaInicialFormulario;
import com.farmacia.service.MedicamentoServicio;
import com.farmacia.service.MovimientoInventarioServicio;
import com.farmacia.util.AvisoFlash;
import com.farmacia.util.RespuestaFormularioAjax;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Controlador web para registrar existencias iniciales sin orden de compra.
 */
@Controller
@RequestMapping("/inventario/existencias-iniciales")
public class ExistenciaInicialControlador {

    private static final String MENSAJE_EXITO = "Existencias iniciales registradas correctamente";

    private record ReglaCampoError(List<String> palabrasClave, String campo) {
    }

    private static final List<ReglaCampoError> REGLAS_CAMPO_ERROR = List.of(
            new ReglaCampoError(List.of("lote", "sumar"), "numeroLote"),
            new ReglaCampoError(List.of("vencimiento"), "fechaVencimiento"),
            new ReglaCampoError(List.of("cantidad"), "cantidad"),
            new ReglaCampoError(List.of("medicamento"), "idMedicamento"));

    private final MovimientoInventarioServicio movimientoServicio;
    private final MedicamentoServicio medicamentoServicio;

    public ExistenciaInicialControlador(
            MovimientoInventarioServicio movimientoServicio,
            MedicamentoServicio medicamentoServicio) {
        this.movimientoServicio = movimientoServicio;
        this.medicamentoServicio = medicamentoServicio;
    }

    @GetMapping
    public String formulario(Model model) {
        if (!model.containsAttribute("formulario")) {
            model.addAttribute("formulario", ExistenciaInicialFormulario.vacio());
        }
        model.addAttribute("medicamentos", medicamentoServicio.listarActivos());
        return "inventario/existencias-iniciales";
    }

    @PostMapping
    public Object registrar(
            @Valid @ModelAttribute("formulario") ExistenciaInicialFormulario formulario,
            BindingResult validacion,
            Authentication autenticacion,
            HttpSession session,
            HttpServletRequest request,
            HttpServletResponse response,
            Model model,
            RedirectAttributes redirectAttributes,
            @RequestHeader(value = "X-Requested-With", required = false) String requestedWith,
            @RequestHeader(value = "Accept", required = false) String accept) {
        boolean esAjax = RespuestaFormularioAjax.esAjax(requestedWith, accept);
        if (validacion.hasErrors()) {
            if (esAjax) {
                return RespuestaFormularioAjax.erroresValidacion(validacion);
            }
            model.addAttribute("medicamentos", medicamentoServicio.listarActivos());
            return "inventario/existencias-iniciales";
        }
        try {
            String usuario = autenticacion != null ? autenticacion.getName() : null;
            movimientoServicio.registrarExistenciaInicial(usuario, formulario);
            return responderExitoRegistro(esAjax, session, request, response, redirectAttributes);
        } catch (IllegalArgumentException e) {
            return responderErrorRegistro(e, esAjax, model);
        }
    }

    private Object responderExitoRegistro(
            boolean esAjax, HttpSession session, HttpServletRequest request,
            HttpServletResponse response, RedirectAttributes redirectAttributes) {
        if (!esAjax) {
            redirectAttributes.addFlashAttribute("exito", MENSAJE_EXITO);
            return "redirect:/movimientos";
        }
        AvisoFlash.guardar(request, response, "/movimientos", MENSAJE_EXITO);
        if (session != null) {
            session.setAttribute("exito", MENSAJE_EXITO);
        }
        return ResponseEntity.ok(Map.of("ok", true, "url", "/movimientos", "mensaje", MENSAJE_EXITO));
    }

    private Object responderErrorRegistro(IllegalArgumentException e, boolean esAjax, Model model) {
        String msg = e.getMessage() != null ? e.getMessage() : "Error al registrar existencias iniciales";
        if (esAjax) {
            String campo = resolverCampoError(msg.toLowerCase());
            return RespuestaFormularioAjax.errorGlobalYCampo(msg, campo, msg);
        }
        model.addAttribute("error", msg);
        model.addAttribute("medicamentos", medicamentoServicio.listarActivos());
        return "inventario/existencias-iniciales";
    }

    private String resolverCampoError(String msgLower) {
        return REGLAS_CAMPO_ERROR.stream()
                .filter(regla -> regla.palabrasClave().stream().anyMatch(msgLower::contains))
                .map(ReglaCampoError::campo)
                .findFirst()
                .orElse("motivo");
    }
}
