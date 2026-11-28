package com.farmacia.config;

import java.util.Arrays;
import java.util.Set;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

public final class PerfilProduccionSeguro
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final Set<String> PERFILES_NO_PRODUCTIVOS = Set.of("dev", "demo");

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        String[] perfilesActivos = applicationContext.getEnvironment().getActiveProfiles();
        if (Arrays.stream(perfilesActivos).noneMatch("prod"::equals)) {
            return;
        }

        String perfilNoProductivo = Arrays.stream(perfilesActivos)
                .filter(PERFILES_NO_PRODUCTIVOS::contains)
                .findFirst()
                .orElse(null);
        if (perfilNoProductivo != null) {
            throw new IllegalStateException(
                    "El perfil 'prod' no puede combinarse con el perfil '" + perfilNoProductivo + "'");
        }
    }
}
