package com.eduoliva.portfolioapi.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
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
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * Seguridad de la API: todo /api/** exige un JWT valido salvo el login.
 * Sin sesiones ni cookies (cada peticion lleva su token), por eso no hace falta proteccion CSRF.
 */
@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {

    /** Emisor ("iss") de los tokens; el decodificador rechaza los que traigan otro. */
    public static final String TOKEN_ISSUER = "portfolio-api";

    private static final int MIN_SECRET_BYTES = 32;
    private static final Pattern BCRYPT_HASH = Pattern.compile("^\\$2[aby]?\\$\\d{2}\\$[./A-Za-z0-9]{53}$");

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
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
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

    @Bean
    public JwtEncoder jwtEncoder(AuthProperties properties) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(signingKey(properties)));
    }

    @Bean
    public JwtDecoder jwtDecoder(AuthProperties properties) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(signingKey(properties))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TOKEN_ISSUER));
        return decoder;
    }

    /** Clave HMAC de firma. Valida tambien el hash de la contrasena, para fallar al arrancar si algo esta mal. */
    private static SecretKey signingKey(AuthProperties properties) {
        if (!BCRYPT_HASH.matcher(properties.passwordHash()).matches()) {
            throw new IllegalStateException("AUTH_PASSWORD_HASH no es un hash BCrypt valido ($2y$12$... de 60 caracteres). "
                    + "Si usas docker compose, ponlo entre comillas simples en el .env para que no interprete los '$'");
        }
        byte[] secret;
        try {
            secret = Base64.getDecoder().decode(properties.jwtSecret());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("AUTH_JWT_SECRET debe estar en Base64 (genera uno con: openssl rand -base64 48)", e);
        }
        if (secret.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("AUTH_JWT_SECRET debe tener al menos " + MIN_SECRET_BYTES
                    + " bytes (genera uno con: openssl rand -base64 48)");
        }
        return new SecretKeySpec(secret, "HmacSHA256");
    }
}
