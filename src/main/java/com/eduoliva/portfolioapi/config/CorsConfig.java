package com.eduoliva.portfolioapi.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

/**
 * CORS para el frontend (portfolio-control), que se sirve desde otro dominio.
 * Origenes permitidos en {@code app.cors.allowed-origins} (variable CORS_ALLOWED_ORIGINS),
 * separados por comas. Admiten comodines, p. ej. {@code https://*.midominio.com}.
 * Lo aplica Spring Security (ver security/SecurityConfig), antes de comprobar el token.
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.allowed-origins:}") String[] allowedOrigins) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        List<String> origins = Arrays.stream(allowedOrigins).map(String::strip).filter(o -> !o.isEmpty()).toList();
        if (origins.isEmpty()) {
            return source; // sin origenes: ninguna peticion de otro dominio
        }
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Step-Up"));
        config.setMaxAge(Duration.ofHours(1));
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
