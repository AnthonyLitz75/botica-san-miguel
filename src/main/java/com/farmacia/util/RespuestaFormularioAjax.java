package com.farmacia.util;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;

/**
 * Utilidades para construir respuestas JSON uniformes en formularios enviados por AJAX.
 */
public final class RespuestaFormularioAjax {

    private static final String CLAVE_ERRORES = "errores";

    private RespuestaFormularioAjax() {
    }

    /** Determina si la petición HTTP espera respuesta JSON/AJAX. */
    public static boolean esAjax(String requestedWith, String accept) {
        return "XMLHttpRequest".equalsIgnoreCase(requestedWith)
                || (accept != null && accept.contains("application/json"));
    }

    /** Extrae los errores de validación de campos y retorna HTTP 400. */
    public static ResponseEntity<Map<String, Object>> erroresValidacion(BindingResult resultado) {
        Map<String, String> errores = new LinkedHashMap<>();
        for (FieldError err : resultado.getFieldErrors()) {
            errores.putIfAbsent(err.getField(), err.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(Map.of(CLAVE_ERRORES, errores));
    }

    /** Guarda el aviso flash y retorna HTTP 200 con la URL de redirección. */
    public static ResponseEntity<Map<String, Object>> exito(
            HttpServletRequest request,
            HttpServletResponse response,
            String url,
            String mensaje) {
        AvisoFlash.guardar(request, response, url, mensaje);
        return ResponseEntity.ok(Map.of("ok", true, "url", url));
    }

    /** Retorna HTTP 400 con un mapa explícito de errores por campo. */
    public static ResponseEntity<Map<String, Object>> errores(Map<String, String> errores) {
        return ResponseEntity.badRequest().body(Map.of(CLAVE_ERRORES, errores));
    }

    /** Retorna HTTP 400 asociando un mensaje a un campo específico. */
    public static ResponseEntity<Map<String, Object>> errorCampo(String campo, String mensaje) {
        return errores(Map.of(campo, mensaje));
    }

    /** Retorna HTTP 400 con mensaje global y error asociado a un campo. */
    public static ResponseEntity<Map<String, Object>> errorGlobalYCampo(
            String mensajeGlobal,
            String campo,
            String mensajeCampo) {
        return ResponseEntity.badRequest().body(Map.of(
                "error", mensajeGlobal,
                CLAVE_ERRORES, Map.of(campo, mensajeCampo)));
    }
}
