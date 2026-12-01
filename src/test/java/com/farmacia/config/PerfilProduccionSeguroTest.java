package com.farmacia.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PerfilProduccionSeguroTest {

    @Test
    void rechazaProduccionCombinadaConDemo() {
        assertPerfilesRechazados("prod", "demo");
    }

    @Test
    void rechazaProduccionCombinadaConDesarrollo() {
        assertPerfilesRechazados("prod", "dev");
    }

    @Test
    void permiteProduccionSinPerfilesLocales() {
        assertPerfilesPermitidos("prod");
    }

    @Test
    void permiteDemoFueraDeProduccion() {
        assertPerfilesPermitidos("demo");
    }

    @Test
    void propiedadesDeProduccionAseguranCookiesYMigraciones() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "REDIS_URL=redis://localhost:6379",
                        "DB_PASSWORD=secreto-prod")
                .run(context -> {
                    assertThat(context.getEnvironment()
                            .getProperty("server.servlet.session.cookie.secure")).isEqualTo("true");
                    assertThat(context.getEnvironment()
                            .getProperty("server.servlet.session.cookie.http-only")).isEqualTo("true");
                    assertThat(context.getEnvironment()
                            .getProperty("server.servlet.session.timeout")).isEqualTo("30m");
                    assertThat(context.getEnvironment()
                            .getProperty("spring.datasource.password")).isEqualTo("secreto-prod");
                    assertThat(context.getEnvironment()
                            .getProperty("spring.flyway.locations")).isEqualTo("classpath:db/migration");
                    assertThat(context.getEnvironment()
                            .getProperty("server.forward-headers-strategy")).isEqualTo("framework");
                    assertThat(context.getEnvironment()
                            .getProperty("spring.data.redis.url")).isEqualTo("redis://localhost:6379");
                    assertThat(context.getEnvironment()
                            .getProperty("spring.data.redis.connect-timeout")).isEqualTo("1s");
                    assertThat(context.getEnvironment()
                            .getProperty("spring.data.redis.timeout")).isEqualTo("1s");
                });
    }

    @Test
    void produccionRequierePasswordDeBaseDeDatos() throws Exception {
        var props = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-prod.properties"));
        assertThat(props.getProperty("spring.datasource.password")).isEqualTo("${DB_PASSWORD}");
    }

    @Test
    void desarrolloNoConfiaEnHeadersReenviadosPorDefecto() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=dev")
                .run(context -> assertThat(context.getEnvironment()
                        .getProperty("server.forward-headers-strategy")).isNull());
    }

    @Test
    void produccionRequiereUrlDeRedis() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=prod")
                .run(context -> assertThatThrownBy(
                        () -> context.getEnvironment().getProperty("spring.data.redis.url"))
                        .isInstanceOf(IllegalArgumentException.class));
    }

    private void assertPerfilesRechazados(String... perfiles) {
        var contexto = contextoConPerfiles(perfiles);
        assertThrows(IllegalStateException.class, () -> new PerfilProduccionSeguro().initialize(contexto));
    }

    private void assertPerfilesPermitidos(String... perfiles) {
        var contexto = contextoConPerfiles(perfiles);
        assertDoesNotThrow(() -> new PerfilProduccionSeguro().initialize(contexto));
    }

    private GenericApplicationContext contextoConPerfiles(String... perfiles) {
        var contexto = new GenericApplicationContext();
        contexto.getEnvironment().setActiveProfiles(perfiles);
        return contexto;
    }
}
