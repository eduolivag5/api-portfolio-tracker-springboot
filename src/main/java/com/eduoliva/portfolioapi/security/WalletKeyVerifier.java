package com.eduoliva.portfolioapi.security;

import com.eduoliva.portfolioapi.exception.InvalidCredentialsException;
import com.eduoliva.portfolioapi.exception.TooManyLoginAttemptsException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HexFormat;

/**
 * Comprueba la clave de Cartera. Es una clave aparte del login y solo sirve para apuntar gastos: el atajo del iPhone
 * no puede hacer el login con passkey. Para que no se pueda adivinar:
 * <ul>
 *   <li>Comparacion en tiempo constante de su huella SHA-256 (la clave es aleatoria y larga: no hace falta bcrypt).</li>
 *   <li>Como mucho {@code maxPerMinute} peticiones por minuto.</li>
 *   <li>Tras {@value #MAX_FAILURES} claves erroneas seguidas, todo bloqueado {@code LOCKOUT}.</li>
 * </ul>
 * Sin clave configurada la funcion no existe (404).
 */
@Component
public class WalletKeyVerifier {

    static final int MAX_FAILURES = 5;
    static final Duration LOCKOUT = Duration.ofMinutes(15);
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final byte[] expectedHash;
    private final int maxPerMinute;
    private final Clock clock = Clock.systemUTC();
    private final Deque<Instant> recent = new ArrayDeque<>();
    private int failures;
    private Instant lockedUntil;

    public WalletKeyVerifier(WalletProperties properties) {
        this.expectedHash = parseHash(properties.keyHash());
        this.maxPerMinute = properties.maxPerMinute();
    }

    public boolean isEnabled() {
        return expectedHash != null;
    }

    public synchronized void verify(String key) {
        if (!isEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        Instant now = clock.instant();
        if (lockedUntil != null && now.isBefore(lockedUntil)) {
            throw new TooManyLoginAttemptsException(Duration.between(now, lockedUntil));
        }
        while (!recent.isEmpty() && !recent.peekFirst().isAfter(now.minus(WINDOW))) {
            recent.pollFirst();
        }
        if (recent.size() >= maxPerMinute) {
            throw new TooManyLoginAttemptsException(Duration.between(now, recent.peekFirst().plus(WINDOW)));
        }
        recent.addLast(now);

        if (key == null || !MessageDigest.isEqual(sha256(key.trim()), expectedHash)) {
            failures++;
            if (failures >= MAX_FAILURES) {
                lockedUntil = now.plus(LOCKOUT);
                failures = 0;
            }
            throw new InvalidCredentialsException("Clave de Cartera no válida");
        }
        failures = 0;
    }

    private static byte[] parseHash(String hex) {
        if (hex == null || hex.isBlank()) {
            return null;
        }
        String clean = hex.trim().toLowerCase();
        if (!clean.matches("[0-9a-f]{64}")) {
            throw new IllegalStateException("app.wallet.key-hash debe ser el SHA-256 de la clave en hexadecimal (64 caracteres)");
        }
        return HexFormat.of().parseHex(clean);
    }

    static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
