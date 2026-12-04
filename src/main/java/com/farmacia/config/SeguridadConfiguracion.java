package com.farmacia.config;

import com.farmacia.seguridad.LimiteSolicitudesFiltro;
import com.farmacia.seguridad.LimitadorSolicitudesRedis;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import java.time.Clock;

@Configuration
@EnableWebSecurity
public class SeguridadConfiguracion {

        @Bean
        public PasswordEncoder passwordEncoder() {
                return PasswordEncoderFactories.createDelegatingPasswordEncoder();
        }

        @Bean
        public org.springframework.security.core.session.SessionRegistry sessionRegistry() {
                return new org.springframework.security.core.session.SessionRegistryImpl();
        }

        @Bean
        public org.springframework.security.web.session.HttpSessionEventPublisher httpSessionEventPublisher() {
                return new org.springframework.security.web.session.HttpSessionEventPublisher();
        }

        @Bean
        @Profile("prod")
        public LimiteSolicitudesFiltro limiteSolicitudesFiltro(LimitadorSolicitudesRedis limitador) {
                return new LimiteSolicitudesFiltro(limitador);
        }

        /** Reloj de la aplicación en la hora de Lima, independiente de la zona del JVM o del contenedor. */
        @Bean
        public Clock clock() {
                return Clock.system(com.farmacia.util.FormatoUltimoAcceso.ZONA_LIMA);
        }

        @Bean
        @Order(1)
        @SuppressWarnings("java:S4502") // CSRF deshabilitado de forma segura: la API REST es stateless y autentica con HTTP Basic sin cookies de sesion
        public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
                        ObjectProvider<LimiteSolicitudesFiltro> filtroLimites)
                        throws Exception {
                http
                                .securityMatcher("/api/**")
                                .authorizeHttpRequests(autorizacion -> autorizacion
                                                .requestMatchers(HttpMethod.GET, "/api/medicamentos",
                                                                "/api/medicamentos/*")
                                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR", "ALMACENERO", "COMPRAS")
                                                .requestMatchers(HttpMethod.POST, "/api/medicamentos")
                                                .hasRole("ADMINISTRADOR")
                                                .requestMatchers(HttpMethod.PUT, "/api/medicamentos/*")
                                                .hasRole("ADMINISTRADOR")
                                                .requestMatchers(HttpMethod.DELETE, "/api/medicamentos/*")
                                                .hasRole("ADMINISTRADOR")
                                                .requestMatchers(HttpMethod.GET, "/api/clientes", "/api/clientes/*")
                                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                                .requestMatchers(HttpMethod.POST, "/api/clientes")
                                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                                .requestMatchers(HttpMethod.PUT, "/api/clientes/*")
                                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                                .requestMatchers(HttpMethod.GET, "/api/alertas", "/api/alertas/**")
                                                .hasAnyRole("ADMINISTRADOR", "COMPRAS", "ALMACENERO", "VENDEDOR")
                                                .anyRequest().denyAll())
                                .httpBasic(Customizer.withDefaults())
                                .headers(headers -> headers
                                                .referrerPolicy(referrer -> referrer
                                                                .policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                                                .contentSecurityPolicy(csp -> csp
                                                                .policyDirectives("default-src 'none'; frame-ancestors 'none'")))
                                .sessionManagement(
                                                sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .csrf(csrf -> csrf.disable());

                var filtro = filtroLimites.getIfAvailable();
                if (filtro != null) {
                        http.addFilterBefore(filtro, BasicAuthenticationFilter.class);
                }

                return http.build();
        }

        /**
         * Publica AuthorizationDeniedEvent cuando una regla de rutas deniega el acceso; lo escucha
         * AuditoriaSeguridadOyente.
         */
        @Bean
        public org.springframework.security.authorization.AuthorizationEventPublisher publicadorEventosAutorizacion(
                        org.springframework.context.ApplicationEventPublisher publicador) {
                return new org.springframework.security.authorization.SpringAuthorizationEventPublisher(publicador);
        }

        @Bean
        @Order(2)
        public SecurityFilterChain securityFilterChain(HttpSecurity http,
                        ObjectProvider<LimiteSolicitudesFiltro> filtroLimites)
                        throws Exception {
                http
                                .authorizeHttpRequests(this::configurarAutorizaciones)
                                .headers(headers -> headers
                                                .referrerPolicy(referrer -> referrer
                                                                .policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                                                .contentSecurityPolicy(csp -> csp
                                                                .policyDirectives(
                                                                                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self'; frame-ancestors 'none'; object-src 'none'; base-uri 'self'; form-action 'self'")))
                                .formLogin(formulario -> formulario
                                                .loginPage("/login")
                                                .loginProcessingUrl("/login")
                                                .defaultSuccessUrl("/medicamentos", true)
                                                .failureUrl("/login?error")
                                                .permitAll())
                                .logout(salida -> salida
                                                .logoutSuccessUrl("/login?logout")
                                                .permitAll())
                                .sessionManagement(sesion -> sesion
                                                .maximumSessions(2)
                                                .sessionRegistry(sessionRegistry())
                                                .expiredUrl("/login?desactivado"));

                var filtro = filtroLimites.getIfAvailable();
                if (filtro != null) {
                        http.addFilterBefore(filtro, UsernamePasswordAuthenticationFilter.class);
                }
                return http.build();
        }

        private void configurarAutorizaciones(
                        AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
                configurarRutasCatalogoEInventario(auth);
                configurarRutasCompras(auth);
                configurarRutasVentasYAdministracion(auth);
                // Seguridad por defecto: toda ruta no declarada se deniega.
                // Una ruta nueva debe tener su regla aquí y su caso en MatrizRutasTest.
                auth.anyRequest().denyAll();
        }

        private void configurarRutasCatalogoEInventario(
                        AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
                auth.requestMatchers("/css/**", "/js/**", "/images/**", "/error", "/favicon.ico").permitAll()
                                .requestMatchers(HttpMethod.GET, "/")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR", "ALMACENERO", "COMPRAS")
                                .requestMatchers(HttpMethod.GET, "/medicamentos", "/medicamentos/{idMedicamento}/lotes")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR", "ALMACENERO", "COMPRAS")
                                .requestMatchers("/medicamentos", "/medicamentos/**").hasRole("ADMINISTRADOR")
                                .requestMatchers(HttpMethod.GET, "/proveedores")
                                .hasAnyRole("ADMINISTRADOR", "COMPRAS", "ALMACENERO")
                                .requestMatchers("/proveedores", "/proveedores/**").hasAnyRole("ADMINISTRADOR", "COMPRAS")
                                .requestMatchers(HttpMethod.GET, "/movimientos", "/movimientos/**")
                                .hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                                .requestMatchers("/movimientos", "/movimientos/**").denyAll()
                                .requestMatchers(HttpMethod.GET, "/salidas/nueva", "/lotes/{idLote}/salida")
                                .hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                                .requestMatchers(HttpMethod.POST, "/salidas/nueva", "/lotes/{idLote}/salida")
                                .hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                                .requestMatchers("/inventario/existencias-iniciales")
                                .hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                                .requestMatchers("/lotes/**").denyAll()
                                .requestMatchers(HttpMethod.GET, "/alertas")
                                .hasAnyRole("ADMINISTRADOR", "COMPRAS", "ALMACENERO", "VENDEDOR")
                                .requestMatchers("/clientes", "/clientes/**").hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                .requestMatchers(HttpMethod.GET, "/categorias")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR", "ALMACENERO", "COMPRAS")
                                .requestMatchers("/categorias", "/categorias/**").hasRole("ADMINISTRADOR");
        }

        private void configurarRutasCompras(
                        AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
                auth.requestMatchers(HttpMethod.GET, "/ordenes-compra", "/ordenes-compra/{idOrden:[0-9]+}")
                                .hasAnyRole("ADMINISTRADOR", "COMPRAS", "ALMACENERO")
                                .requestMatchers(HttpMethod.GET, "/ordenes-compra/nuevo")
                                .hasAnyRole("ADMINISTRADOR", "COMPRAS")
                                .requestMatchers(HttpMethod.POST, "/ordenes-compra")
                                .hasAnyRole("ADMINISTRADOR", "COMPRAS")
                                .requestMatchers(HttpMethod.GET, "/ordenes-compra/{idOrden:[0-9]+}/recepcion")
                                .hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                                .requestMatchers(HttpMethod.POST, "/ordenes-compra/{idOrden:[0-9]+}/recepcion")
                                .hasAnyRole("ADMINISTRADOR", "ALMACENERO")
                                .requestMatchers(HttpMethod.POST, "/ordenes-compra/{idOrden:[0-9]+}/cancelar")
                                .hasAnyRole("ADMINISTRADOR", "COMPRAS")
                                .requestMatchers("/ordenes-compra", "/ordenes-compra/**").denyAll();
        }

        private void configurarRutasVentasYAdministracion(
                        AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
                auth.requestMatchers(HttpMethod.GET, "/ventas/nueva", "/ventas/preparacion",
                                "/ventas/preparacion/medicamentos", "/ventas/preparacion/clientes")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                .requestMatchers(HttpMethod.POST, "/ventas/preparacion", "/ventas/preparacion/deshacer")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                .requestMatchers(HttpMethod.DELETE, "/ventas/preparacion",
                                                "/ventas/preparacion/{idMedicamento:[0-9]+}")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                .requestMatchers(HttpMethod.PUT, "/ventas/preparacion/{idMedicamento:[0-9]+}/descuento",
                                                "/ventas/preparacion/{idMedicamento:[0-9]+}/cantidad")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                .requestMatchers(HttpMethod.POST, "/ventas/confirmar")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                .requestMatchers(HttpMethod.GET, "/ventas/{idVenta:[0-9]+}")
                                .hasAnyRole("ADMINISTRADOR", "VENDEDOR")
                                .requestMatchers(HttpMethod.GET, "/ventas").hasRole("ADMINISTRADOR")
                                .requestMatchers(HttpMethod.GET, "/ventas/mias").hasRole("VENDEDOR")
                                .requestMatchers("/usuarios", "/usuarios/**").hasRole("ADMINISTRADOR")
                                .requestMatchers("/reportes", "/reportes/**").hasRole("ADMINISTRADOR")
                                .requestMatchers(HttpMethod.GET, "/auditoria", "/auditoria.csv").hasRole("ADMINISTRADOR")
                                .requestMatchers(HttpMethod.GET, "/fragmentacion").hasRole("ADMINISTRADOR");
        }
}
