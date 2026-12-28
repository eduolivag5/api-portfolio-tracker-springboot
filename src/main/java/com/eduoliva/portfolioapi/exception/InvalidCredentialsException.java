package com.eduoliva.portfolioapi.exception;

/** Clave incorrecta (401). */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        this("Clave incorrecta");
    }

    public InvalidCredentialsException(String message) {
        super(message);
    }
}
