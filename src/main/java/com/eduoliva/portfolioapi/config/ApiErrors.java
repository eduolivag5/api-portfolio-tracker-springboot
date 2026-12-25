package com.eduoliva.portfolioapi.config;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.http.ProblemDetail;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Respuestas de error reutilizables para la documentacion OpenAPI.
 * Reflejan lo que devuelve {@link com.eduoliva.portfolioapi.exception.GlobalExceptionHandler}.
 */
public final class ApiErrors {

    private ApiErrors() {
    }

    /** 400: validacion de campos o regla de negocio incumplida. */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @ApiResponse(responseCode = "400", description = "Datos no validos o regla de negocio incumplida",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class),
                    examples = {
                            @ExampleObject(name = "Validacion", summary = "Campos no validos (incluye `errors`)", value = """
                                    {
                                      "title": "Bad Request",
                                      "status": 400,
                                      "detail": "Datos de entrada no validos",
                                      "errors": { "name": "no debe estar vacío", "type": "no debe ser nulo" }
                                    }"""),
                            @ExampleObject(name = "Regla de negocio", summary = "Regla de negocio incumplida", value = """
                                    {
                                      "title": "Bad Request",
                                      "status": 400,
                                      "detail": "Ya existe una cuenta con el nombre Cuenta nomina"
                                    }""")
                    }))
    public @interface BadRequest {
    }

    /** 404: el recurso indicado no existe. */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @ApiResponse(responseCode = "404", description = "Recurso no encontrado",
            content = @Content(mediaType = "application/problem+json",
                    schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(value = """
                            {
                              "title": "Not Found",
                              "status": 404,
                              "detail": "Cuenta no encontrado con id 99"
                            }""")))
    public @interface NotFound {
    }
}
