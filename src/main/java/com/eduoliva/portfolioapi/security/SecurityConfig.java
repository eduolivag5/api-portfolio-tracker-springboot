package com.eduoliva.portfolioapi.security;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Seguridad de la API: todo /api/** exige un JWT de acceso salvo los pasos del login (con clave o desde un dispositivo de confianza)
 * y el registro de pagos de Cartera, que lleva su propia clave limitada (ver WalletKeyVerifier).
 * Sin sesiones ni cookies (cada peticion lleva su token), por eso no hace falta proteccion CSRF.
 */
@Configuration
@EnableConfigurationProperties({AuthProperties.class, WebAuthnProperties.class, WalletProperties.class})
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults()) // usa el bean corsConfigurationSource (config/CorsConfig)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/login/passkey",
                                "/api/auth/login/device/options", "/api/auth/login/device").permitAll()
                        // El atajo de Cartera no lleva JWT: su clave propia la comprueba WalletKeyVerifier
                        .requestMatchers(HttpMethod.POST, "/api/wallet/transactions").permitAll()
                        // Solo existen si API_DOCS_ENABLED=true; si no, responden 404
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs.jwt(Customizer.withDefaults()))
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Evita que Spring Boot cree un usuario por defecto con contrasena generada: el login va por AuthService. */
    @Bean
    public UserDetailsService userDetailsService() {
        return new InMemoryUserDetailsManager();
    }

    /** Solo acepta tokens de acceso: los de un paso intermedio con passkey no abren la API. */
    @Bean
    public JwtDecoder jwtDecoder(TokenService tokenService) {
        return tokenService.accessTokenDecoder();
    }
}
