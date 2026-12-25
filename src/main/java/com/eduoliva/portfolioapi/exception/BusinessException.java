package com.eduoliva.portfolioapi.exception;

/** Error de reglas de negocio (duplicados, datos incoherentes...). Se devuelve como 400. */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
