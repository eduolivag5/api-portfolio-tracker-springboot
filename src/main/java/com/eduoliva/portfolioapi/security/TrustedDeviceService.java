package com.eduoliva.portfolioapi.security;

import com.eduoliva.portfolioapi.dto.DeviceLoginRequest;
import com.eduoliva.portfolioapi.dto.PasskeyOptions;
import com.eduoliva.portfolioapi.dto.TrustDeviceRequest;
import com.eduoliva.portfolioapi.dto.TrustedDeviceGrant;
import com.eduoliva.portfolioapi.dto.TrustedDeviceResponse;
import com.eduoliva.portfolioapi.entity.TrustedDevice;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.TrustedDeviceRepository;
import com.webauthn4j.util.Base64UrlUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Dispositivos de confianza: navegadores en los que la clave escrita se sustituye por una clave propia del dispositivo.
 * <ul>
 *   <li>Solo se recuerda un navegador al terminar un login completo (clave + passkey): una sesion robada no basta.</li>
 *   <li>Entrar desde el exige dos firmas del mismo reto: la de la clave del dispositivo (no exportable, no sale de ese
 *   navegador) y la de una passkey con verificacion del usuario (Face ID...). Siguen siendo dos factores: aunque alguien
 *   copie tu passkey a otro aparato (p. ej. desde tu cuenta de iCloud), sin este navegador necesita la clave.</li>
 *   <li>La confianza caduca a los {@code AUTH_TRUSTED_DEVICE_TTL} de recordarlo, y se puede retirar en cualquier momento.</li>
 * </ul>
 */
@Slf4j
@Service
public class TrustedDeviceService {

    /** Como mucho estos navegadores recordados a la vez; al pasar, se olvida el mas antiguo. */
    static final int MAX_DEVICES = 10;
    /** Prefijo de lo que firma el dispositivo, para que esa firma no valga para ninguna otra cosa. */
    static final String SIGNED_PREFIX = "portfolio-device-login:";
    private static final String SIGNATURE_ALGORITHM = "SHA256withECDSAinP1363Format";

    private final TrustedDeviceRepository repository;
    private final PasskeyService passkeyService;
    private final TokenService tokenService;
    private final AuthProperties properties;
    private final Clock clock = Clock.systemUTC();
    private final SecureRandom random = new SecureRandom();

    public TrustedDeviceService(TrustedDeviceRepository repository, PasskeyService passkeyService, TokenService tokenService,
                                AuthProperties properties) {
        this.repository = repository;
        this.passkeyService = passkeyService;
        this.tokenService = tokenService;
        this.properties = properties;
    }

    /** Se puede entrar con dispositivo de confianza: activado, sin modo rescate y con alguna passkey registrada. */
    public boolean isAvailable() {
        return properties.trustedDevices() && !properties.passkeyRecovery() && passkeyService.hasPasskeys();
    }

    /**
     * Comprueba la clave publica antes de nada (para no gastar el reto del login si viene mal).
     *
     * @throws BusinessException si no es una clave publica ECDSA P-256
     */
    public PublicKey validate(TrustDeviceRequest request) {
        try {
            return parsePublicKey(request.publicKey());
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new BusinessException("La clave del dispositivo no es valida (se espera ECDSA P-256 en formato spki)");
        }
    }

    /** Recuerda el navegador tras un login completo. */
    @Transactional
    public TrustedDeviceGrant trust(TrustDeviceRequest request) {
        validate(request);
        Instant now = clock.instant();
        repository.deleteByExpiresAtLessThanEqual(now);
        List<TrustedDevice> existing = repository.findAllByOrderByCreatedAtAsc();
        existing.stream().limit(Math.max(0, existing.size() - MAX_DEVICES + 1)).forEach(repository::delete);

        TrustedDevice device = new TrustedDevice();
        device.setDeviceId(newDeviceId());
        device.setName(request.name().strip());
        device.setPublicKey(request.publicKey().strip());
        device.setExpiresAt(now.plus(properties.trustedDeviceTtl()));
        repository.save(device);
        log.info("Dispositivo de confianza recordado: {}", device.getName());
        return new TrustedDeviceGrant(device.getDeviceId(), device.getExpiresAt());
    }

    /**
     * Reto para entrar desde un dispositivo de confianza: lo firman el dispositivo y una passkey.
     *
     * @throws UntrustedDeviceException si el dispositivo no esta recordado, caduco o la funcion no esta disponible
     */
    @Transactional
    public PasskeyOptions.LoginChallenge startLogin(String deviceId) {
        if (!isAvailable()) {
            throw new UntrustedDeviceException();
        }
        TrustedDevice device = findValid(deviceId);
        return passkeyService.startAssertion(TokenService.USE_DEVICE_LOGIN, AuthService.OWNER,
                Map.of(TokenService.CLAIM_DEVICE, device.getDeviceId()));
    }

    /**
     * Verifica las dos firmas del reto: la del dispositivo y la de la passkey.
     *
     * @return el usuario que inicio el login
     * @throws UntrustedDeviceException si el dispositivo ya no es de confianza o su firma no es valida
     * @throws PasskeyService.PasskeyVerificationException si la passkey no es valida
     * @throws TokenService.InvalidFlowTokenException si el reto no es valido, caduco o ya se uso
     */
    @Transactional
    public String finishLogin(DeviceLoginRequest request) {
        Jwt flow = tokenService.consumeFlowToken(request.flowToken(), TokenService.USE_DEVICE_LOGIN);
        if (!isAvailable()) {
            throw new UntrustedDeviceException();
        }
        TrustedDevice device = findValid(flow.getClaimAsString(TokenService.CLAIM_DEVICE));
        String challenge = flow.getClaimAsString(TokenService.CLAIM_CHALLENGE);
        if (!signatureMatches(device, challenge, request.signature())) {
            log.warn("Firma de dispositivo no valida: {}", device.getName());
            throw new UntrustedDeviceException();
        }
        String username = passkeyService.verifyAssertion(flow, request.credential());
        device.setLastUsedAt(clock.instant());
        return username;
    }

    @Transactional(readOnly = true)
    public List<TrustedDeviceResponse> list() {
        Instant now = clock.instant();
        return repository.findAllByOrderByCreatedAtAsc().stream()
                .filter(d -> !d.isExpired(now))
                .sorted(Comparator.comparing(TrustedDevice::getCreatedAt).reversed())
                .map(TrustedDeviceResponse::from)
                .toList();
    }

    @Transactional
    public void delete(Long id) {
        TrustedDevice device = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Dispositivo", id));
        repository.delete(device);
        log.info("Dispositivo de confianza olvidado: {}", device.getName());
    }

    // ---------- Utilidades ----------

    private TrustedDevice findValid(String deviceId) {
        if (deviceId == null) {
            throw new UntrustedDeviceException();
        }
        TrustedDevice device = repository.findByDeviceId(deviceId).orElseThrow(UntrustedDeviceException::new);
        if (device.isExpired(clock.instant())) {
            repository.delete(device);
            throw new UntrustedDeviceException();
        }
        return device;
    }

    private static boolean signatureMatches(TrustedDevice device, String challenge, String signature) {
        try {
            Signature verifier = Signature.getInstance(SIGNATURE_ALGORITHM);
            verifier.initVerify(parsePublicKey(device.getPublicKey()));
            verifier.update((SIGNED_PREFIX + challenge).getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64UrlUtil.decode(signature));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private static PublicKey parsePublicKey(String base64) throws GeneralSecurityException {
        PublicKey key = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64.strip())));
        if (!(key instanceof ECPublicKey ec) || ec.getParams().getCurve().getField().getFieldSize() != 256) {
            throw new GeneralSecurityException("Se espera una clave P-256");
        }
        return key;
    }

    private String newDeviceId() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64UrlUtil.encodeToString(bytes);
    }

    /** El dispositivo no esta recordado, caduco, su firma no vale o la funcion esta desactivada. */
    public static class UntrustedDeviceException extends RuntimeException {
        public UntrustedDeviceException() {
            super("Este dispositivo ya no es de confianza");
        }
    }
}
