package com.farmacia.seguridad;

import java.io.IOException;
import java.time.Duration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

public class LimiteSolicitudesFiltro extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(LimiteSolicitudesFiltro.class);
    private static final int LIMITE_LOGIN = 10;
    private static final Duration VENTANA_LOGIN = Duration.ofMinutes(15);
    private static final int LIMITE_API = 120;
    private static final Duration VENTANA_API = Duration.ofMinutes(1);

    private final LimitadorSolicitudesRedis limitador;

    public LimiteSolicitudesFiltro(LimitadorSolicitudesRedis limitador) {
        this.limitador = limitador;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !(("POST".equals(request.getMethod()) && "/login".equals(path))
                || "/api".equals(path)
                || path.startsWith("/api/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getServletPath();
        boolean esLogin = "/login".equals(path);
        String grupo = esLogin ? "login" : "api";
        int limite = esLogin ? LIMITE_LOGIN : LIMITE_API;
        Duration ventana = esLogin ? VENTANA_LOGIN : VENTANA_API;
        String ip = request.getRemoteAddr();

        if (ip == null || ip.isBlank()) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            return;
        }

        LimitadorSolicitudesRedis.DecisionLimite decision;
        try {
            decision = limitador.evaluar(grupo, ip, limite, ventana);
        } catch (DataAccessException excepcion) {
            log.error("Redis no está disponible para aplicar el límite de solicitudes; se rechaza {} {}.",
                    request.getMethod(), path, excepcion);
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            return;
        }

        if (!decision.permitida()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write("Demasiadas solicitudes. Inténtelo de nuevo más tarde.");
            return;
        }

        chain.doFilter(request, response);
    }
}
