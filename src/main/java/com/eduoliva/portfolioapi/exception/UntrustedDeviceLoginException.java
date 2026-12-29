package com.eduoliva.portfolioapi.exception;

/**
 * El dispositivo ya no es de confianza (olvidado, caducado o la funcion desactivada): 401 con {@code code}
 * UNTRUSTED_DEVICE, para que el navegador borre su clave y vuelva a pedir la clave escrita.
 */
public class UntrustedDeviceLoginException extends InvalidCredentialsException {

    public static final String CODE = "UNTRUSTED_DEVICE";

    public UntrustedDeviceLoginException() {
        super("Este dispositivo ya no es de confianza. Entra con tu clave");
    }
}
