package com.farmacia.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Duration;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.data.redis.RedisConnectionFailureException;

class LimiteSolicitudesFiltroTest {

    private LimitadorSolicitudesRedis limitador;
    private LimiteSolicitudesFiltro filtro;

    @BeforeEach
    void setUp() {
        limitador = mock(LimitadorSolicitudesRedis.class);
        filtro = new LimiteSolicitudesFiltro(limitador);
    }

    @Test
    void limitaIntentosDeLoginPorIpYDevuelveRetryAfter() throws ServletException, IOException {
        when(limitador.evaluar("login", "203.0.113.10", 10, Duration.ofMinutes(15)))
                .thenReturn(new LimitadorSolicitudesRedis.DecisionLimite(false, 420));
        var request = request("POST", "/login", "203.0.113.10");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        filtro.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("420");
        assertThat(chain.getRequest()).isNull();
        verify(limitador).evaluar("login", "203.0.113.10", 10, Duration.ofMinutes(15));
    }

    @Test
    void limitaApiConVentanaYGrupoSeparados() throws ServletException, IOException {
        when(limitador.evaluar("api", "203.0.113.11", 120, Duration.ofMinutes(1)))
                .thenReturn(new LimitadorSolicitudesRedis.DecisionLimite(true, 0));
        var request = request("GET", "/api/clientes", "203.0.113.11");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        filtro.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isSameAs(request);
        verify(limitador).evaluar("api", "203.0.113.11", 120, Duration.ofMinutes(1));
    }

    @Test
    void noLimitaGetLoginNiRutasWebNiRecursosEstaticos() throws ServletException, IOException {
        for (var path : new String[] { "/login", "/medicamentos", "/css/app.css" }) {
            var request = request("GET", path, "203.0.113.12");
            var response = new MockHttpServletResponse();

            filtro.doFilter(request, response, new MockFilterChain());

            assertThat(response.getStatus()).isEqualTo(200);
        }

        verifyNoInteractions(limitador);
    }

    @Test
    void redisNoDisponibleDevuelve503SinPermitirLaSolicitud() throws ServletException, IOException {
        when(limitador.evaluar("api", "203.0.113.13", 120, Duration.ofMinutes(1)))
                .thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        var request = request("GET", "/api/alertas", "203.0.113.13");
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        filtro.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(chain.getRequest()).isNull();
    }

    private MockHttpServletRequest request(String method, String path, String remoteAddress) {
        var request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.setRemoteAddr(remoteAddress);
        return request;
    }
}
