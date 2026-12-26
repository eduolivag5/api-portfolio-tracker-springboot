package com.eduoliva.portfolioapi.exception;

/** Un servicio externo (p. ej. el de precios de criptomonedas) no responde o da error. Se devuelve como 502. */
public class ExternalServiceException extends RuntimeException {

    public ExternalServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
