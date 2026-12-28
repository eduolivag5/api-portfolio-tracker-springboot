package com.eduoliva.portfolioapi.exception;

/** Usuario o contrasena incorrectos (401). No dice cual de los dos falla. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        this("Usuario o contrasena incorrectos");
    }

    public InvalidCredentialsException(String message) {
        super(message);
    }
}
