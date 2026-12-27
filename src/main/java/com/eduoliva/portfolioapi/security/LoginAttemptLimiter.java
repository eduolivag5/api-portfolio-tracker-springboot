package com.eduoliva.portfolioapi.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Frena los ataques de fuerza bruta contra el login: tras {@code maxFailedAttempts} fallos desde
 * una misma IP dentro de la ventana {@code lockout}, esa IP no puede intentarlo hasta que pase el bloqueo.
 * Se guarda en memoria: un reinicio de la API borra los contadores.
 */
@Component
public class LoginAttemptLimiter {

    /** Por encima de este numero de IPs registradas se purgan las que ya no cuentan. */
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final int maxFailedAttempts;
    private final Duration lockout;
    private final Clock clock = Clock.systemUTC();
    private final Map<String, Attempts> attemptsByIp = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(AuthProperties properties) {
        this.maxFailedAttempts = properties.maxFailedAttempts();
        this.lockout = properties.lockout();
    }

    /** Tiempo que le queda de bloqueo a la IP, o {@link Duration#ZERO} si puede intentarlo. */
    public Duration remainingLockout(String ip) {
        Attempts attempts = attemptsByIp.get(ip);
        if (attempts == null || attempts.lockedUntil == null) {
            return Duration.ZERO;
        }
        Duration remaining = Duration.between(clock.instant(), attempts.lockedUntil);
        return remaining.isNegative() ? Duration.ZERO : remaining;
    }

    public void recordFailure(String ip) {
        Instant now = clock.instant();
        if (attemptsByIp.size() > CLEANUP_THRESHOLD) {
            attemptsByIp.values().removeIf(a -> a.isExpired(now, lockout));
        }
        attemptsByIp.compute(ip, (key, current) -> {
            Attempts attempts = current == null || current.isExpired(now, lockout) ? new Attempts(now) : current;
            attempts.failures++;
            if (attempts.failures >= maxFailedAttempts) {
                attempts.lockedUntil = now.plus(lockout);
            }
            return attempts;
        });
    }

    public void recordSuccess(String ip) {
        attemptsByIp.remove(ip);
    }

    private static final class Attempts {
        private final Instant windowStart;
        private int failures;
        private Instant lockedUntil;

        private Attempts(Instant windowStart) {
            this.windowStart = windowStart;
        }

        /** Ya no cuenta: la ventana de fallos paso sin llegar al bloqueo, o el bloqueo termino. */
        private boolean isExpired(Instant now, Duration lockout) {
            return lockedUntil != null ? !now.isBefore(lockedUntil) : !now.isBefore(windowStart.plus(lockout));
        }
    }
}
