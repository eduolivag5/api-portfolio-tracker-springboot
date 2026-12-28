package com.eduoliva.portfolioapi;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Los secretos se leen de un archivo por secreto (como los monta docker compose en /run/secrets),
 * con el mismo nombre que la variable, y sin el salto de linea final que suelen llevar.
 */
class SecretsFilesTests {

    @Configuration
    static class Empty {
    }

    @Test
    void secretFilesAreReadByVariableName(@TempDir Path secrets) throws Exception {
        Files.writeString(secrets.resolve("DB_PASSWORD"), "p$ss'w\"rd con espacios\n");
        Files.writeString(secrets.resolve("AUTH_PASSWORD_HASH"), "$2y$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234\n");

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(Empty.class)
                .web(WebApplicationType.NONE)
                .properties(
                        "spring.config.name=no-existe", // sin application.properties: solo la importacion de secretos
                        "spring.config.import=optional:configtree:" + secrets.toAbsolutePath() + "/")
                .run()) {
            Environment env = context.getEnvironment();
            // Asi los usa application.properties: ${DB_PASSWORD}, ${AUTH_PASSWORD_HASH}...
            assertThat(env.resolvePlaceholders("${DB_PASSWORD}")).isEqualTo("p$ss'w\"rd con espacios");
            assertThat(env.resolvePlaceholders("${AUTH_PASSWORD_HASH}"))
                    .isEqualTo("$2y$12$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ01234");
        }
    }
}
