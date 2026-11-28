package com.farmacia.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@Testcontainers(disabledWithoutDocker = true)
class LimitadorSolicitudesRedisIntegrationTest {

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    private LettuceConnectionFactory connectionFactory;
    private LimitadorSolicitudesRedis limitador;

    @BeforeEach
    void setUp() {
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        connectionFactory.start();
        var template = new StringRedisTemplate(connectionFactory);
        template.afterPropertiesSet();
        limitador = new LimitadorSolicitudesRedis(template);
    }

    @AfterEach
    void tearDown() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
    }

    @Test
    void cuentaDeFormaAtomicaYSeparaIpYGrupo() {
        var firstIpResults = new ArrayList<LimitadorSolicitudesRedis.DecisionLimite>();

        for (int attempt = 0; attempt < 3; attempt++) {
            firstIpResults.add(limitador.evaluar("login", "203.0.113.20", 2, Duration.ofMinutes(15)));
        }

        assertThat(firstIpResults).extracting(LimitadorSolicitudesRedis.DecisionLimite::permitida)
                .containsExactly(true, true, false);
        assertThat(firstIpResults.get(2).retryAfterSeconds()).isPositive();
        assertThat(limitador.evaluar("login", "203.0.113.21", 2, Duration.ofMinutes(15)).permitida()).isTrue();
        assertThat(limitador.evaluar("api", "203.0.113.20", 2, Duration.ofMinutes(1)).permitida()).isTrue();
    }

    @Test
    void concurrentRequestsCannotExceedLimit() throws Exception {
        int limit = 7;
        int requestCount = 24;
        var ready = new CountDownLatch(requestCount);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(requestCount);
        try {
            List<java.util.concurrent.Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < requestCount; i++) {
                results.add(executor.submit(() -> {
                    ready.countDown();
                    start.await();
                    return limitador.evaluar("api", "203.0.113.22", limit, Duration.ofMinutes(1)).permitida();
                }));
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            long allowed = 0;
            for (var result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    allowed++;
                }
            }

            assertThat(allowed).isEqualTo(limit);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }
}
