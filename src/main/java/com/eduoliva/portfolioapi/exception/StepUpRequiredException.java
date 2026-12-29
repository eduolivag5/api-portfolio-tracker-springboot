package com.eduoliva.portfolioapi.exception;

/** Accion sensible sin confirmar con una passkey, o con una confirmacion no valida (403). */
public class StepUpRequiredException extends RuntimeException {

    public StepUpRequiredException() {
        this("Confirma con tu llave de acceso para continuar");
    }

    public StepUpRequiredException(String message) {
        super(message);
    }
}
