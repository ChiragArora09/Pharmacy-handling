package com.chirag.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.security.oauth2.resource.servlet.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.time.Clock;

// Switches on login-token security in every service that has this module on its classpath.
// A service needs no code for it: only the JWT_SECRET variable (see application.yml).
//
// The rules, in short:
//   1. Everything needs a valid token, except Swagger and the paths listed in app.security.public-paths.
//   2. Paths that start with /internal are for other services (role SERVICE) or the operator (role ADMIN).
//   3. Who may do what inside a service is set per endpoint with @PreAuthorize, and per record in the code.
//
// It is ordered before Spring Boot's own security setup, so Boot's default login form never appears.
@AutoConfiguration(before = {
        SecurityAutoConfiguration.class,
        UserDetailsServiceAutoConfiguration.class,
        OAuth2ResourceServerAutoConfiguration.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableWebSecurity
@EnableMethodSecurity
public class CommonSecurityAutoConfiguration {

    static final String DEFAULT_ISSUER = "prescription-refill-system";

    // Open to everyone: the Swagger pages, Spring's error page and the health check (it says UP or DOWN and nothing else).
    static final String[] ALWAYS_PUBLIC = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error",
            "/actuator/health", "/actuator/health/**"};

    @Bean
    @ConditionalOnMissingBean
    public JwtDecoder jwtDecoder(
            @Value("${app.security.jwt.secret:}") String secret,
            @Value("${app.security.jwt.issuer:" + DEFAULT_ISSUER + "}") String issuer) {
        return JwtVerifier.decoder(JwtSecret.toKey(secret), issuer);
    }

    @Bean
    @ConditionalOnMissingBean
    public JwtIssuer jwtIssuer(
            @Value("${app.security.jwt.secret:}") String secret,
            @Value("${app.security.jwt.issuer:" + DEFAULT_ISSUER + "}") String issuer,
            ObjectProvider<Clock> clock) {
        return new JwtIssuer(JwtSecret.toKey(secret), issuer, clock.getIfAvailable(Clock::systemUTC));
    }

    // Runs before the security filters, so even a refused (401, 403) request has its correlation id in the log.
    @Bean
    public FilterRegistrationBean<CorrelationIdFilter> correlationIdFilter() {
        FilterRegistrationBean<CorrelationIdFilter> registration = new FilterRegistrationBean<>(new CorrelationIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public SecurityFilterChain commonSecurityFilterChain(
            HttpSecurity http,
            JwtDecoder jwtDecoder,
            ObjectMapper objectMapper,
            @Value("${app.security.public-paths:}") String[] extraPublicPaths) throws Exception {

        SecurityErrorWriter errorWriter = new SecurityErrorWriter(objectMapper);
        RestAuthenticationEntryPoint entryPoint = new RestAuthenticationEntryPoint(errorWriter);
        RestAccessDeniedHandler deniedHandler = new RestAccessDeniedHandler(errorWriter);

        String[] publicPaths = new String[ALWAYS_PUBLIC.length + extraPublicPaths.length];
        System.arraycopy(ALWAYS_PUBLIC, 0, publicPaths, 0, ALWAYS_PUBLIC.length);
        System.arraycopy(extraPublicPaths, 0, publicPaths, ALWAYS_PUBLIC.length, extraPublicPaths.length);

        http
                // No cookies and no browser session: every call carries its own token, so CSRF does not apply.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(publicPaths).permitAll()
                        .requestMatchers("/internal/**").hasAnyRole("SERVICE", "ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler)
                        .jwt(jwt -> jwt
                                .decoder(jwtDecoder)
                                .jwtAuthenticationConverter(roleConverter())));
        return http.build();
    }

    // The token's "role" claim (PATIENT, PHARMACY, ...) becomes the Spring authority ROLE_PATIENT, ROLE_PHARMACY, ...
    // That is what hasRole('PATIENT') in @PreAuthorize checks.
    static JwtAuthenticationConverter roleConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    // Adds the Authorize button (paste a token once) to every service's Swagger page.
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "io.swagger.v3.oas.models.OpenAPI")
    static class SwaggerBearerConfiguration {

        @Bean
        @ConditionalOnMissingBean
        OpenAPI openApi(@Value("${spring.application.name:service}") String serviceName) {
            return new OpenAPI()
                    .info(new Info().title(serviceName).version("v1"))
                    .components(new Components().addSecuritySchemes("bearerAuth",
                            new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                    .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
        }
    }
}
