package com.eduoliva.portfolioapi.exception;

import lombok.Getter;

import java.time.Duration;

/** Demasiados intentos de login fallidos desde la misma IP (429). */
@Getter
public class TooManyLoginAttemptsException extends RuntimeException {

    private final Duration retryAfter;

    public TooManyLoginAttemptsException(Duration retryAfter) {
        super("Demasiados intentos fallidos. Vuelve a intentarlo en " + Math.max(1, retryAfter.toMinutes()) + " min");
        this.retryAfter = retryAfter;
    }
}
