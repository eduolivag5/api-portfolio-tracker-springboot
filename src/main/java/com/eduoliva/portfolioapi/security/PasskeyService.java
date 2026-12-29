package com.eduoliva.portfolioapi.security;

import com.eduoliva.portfolioapi.dto.PasskeyLoginRequest;
import com.eduoliva.portfolioapi.dto.PasskeyOptions;
import com.eduoliva.portfolioapi.dto.PasskeyRegistrationRequest;
import com.eduoliva.portfolioapi.dto.PasskeyResponse;
import com.eduoliva.portfolioapi.entity.PasskeyCredential;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.PasskeyCredentialRepository;
import com.webauthn4j.WebAuthnManager;
import com.webauthn4j.converter.AttestedCredentialDataConverter;
import com.webauthn4j.converter.util.ObjectConverter;
import com.webauthn4j.credential.CredentialRecord;
import com.webauthn4j.credential.CredentialRecordImpl;
import com.webauthn4j.data.AuthenticationData;
import com.webauthn4j.data.AuthenticationParameters;
import com.webauthn4j.data.AuthenticatorTransport;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.RegistrationData;
import com.webauthn4j.data.RegistrationParameters;
import com.webauthn4j.data.attestation.authenticator.AttestedCredentialData;
import com.webauthn4j.data.attestation.authenticator.AuthenticatorData;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.attestation.statement.NoneAttestationStatement;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.data.extension.authenticator.AuthenticationExtensionsAuthenticatorOutputs;
import com.webauthn4j.server.ServerProperty;
import com.webauthn4j.util.Base64UrlUtil;
import com.webauthn4j.util.exception.WebAuthnException;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Passkeys (WebAuthn) como segundo factor: alta, verificacion en el login, listado y baja.
 * El reto de cada operacion viaja firmado en un token de un solo uso (ver {@link TokenService}).
 * Se exige verificacion del usuario (Face ID, huella, PIN...), no basta con tener el dispositivo.
 */
@Slf4j
@Service
public class PasskeyService {

    private static final Duration FLOW_TTL = Duration.ofMinutes(5);
    private static final long TIMEOUT_MS = FLOW_TTL.toMillis();
    private static final String PUBLIC_KEY = "public-key";
    /** Algoritmos de firma admitidos: ES256 (Apple, Android, Windows...), EdDSA y RS256 (Windows Hello antiguo). */
    private static final List<COSEAlgorithmIdentifier> ALGORITHMS =
            List.of(COSEAlgorithmIdentifier.ES256, COSEAlgorithmIdentifier.EdDSA, COSEAlgorithmIdentifier.RS256);

    private final PasskeyCredentialRepository repository;
    private final TokenService tokenService;
    private final WebAuthnProperties properties;
    private final Set<Origin> origins;
    private final WebAuthnManager webAuthnManager = WebAuthnManager.createNonStrictWebAuthnManager();
    private final AttestedCredentialDataConverter credentialDataConverter =
            new AttestedCredentialDataConverter(new ObjectConverter());
    private final SecureRandom random = new SecureRandom();

    public PasskeyService(PasskeyCredentialRepository repository, TokenService tokenService, WebAuthnProperties properties) {
        this.repository = repository;
        this.tokenService = tokenService;
        this.properties = properties;
        this.origins = properties.origins().stream().map(String::strip).map(Origin::new).collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public boolean hasPasskeys() {
        return repository.count() > 0;
    }

    // ---------- Login ----------

    /** Reto del segundo paso del login, para cualquiera de las passkeys registradas. */
    @Transactional(readOnly = true)
    public PasskeyOptions.LoginChallenge startLogin(String username) {
        return startAssertion(TokenService.USE_PASSKEY_LOGIN, username);
    }

    /**
     * Verifica la firma del reto del login con la passkey.
     *
     * @return el usuario que inicio el login
     * @throws PasskeyVerificationException si la passkey no es valida o no esta registrada
     */
    @Transactional
    public String finishLogin(PasskeyLoginRequest request) {
        return verifyAssertion(request, TokenService.USE_PASSKEY_LOGIN);
    }

    /**
     * Reto que hay que firmar con cualquiera de las passkeys registradas.
     *
     * @param use para que sirve (login o confirmar una accion sensible); el reto solo vale para eso
     */
    @Transactional(readOnly = true)
    public PasskeyOptions.LoginChallenge startAssertion(String use, String username) {
        return startAssertion(use, username, Map.of());
    }

    /** Igual, guardando ademas {@code extraClaims} en el token del reto (p. ej. el dispositivo de confianza). */
    @Transactional(readOnly = true)
    public PasskeyOptions.LoginChallenge startAssertion(String use, String username, Map<String, Object> extraClaims) {
        String challenge = newChallenge();
        List<PasskeyOptions.Descriptor> allowed = repository.findAll().stream().map(PasskeyService::descriptor).toList();
        PasskeyOptions.Request options = new PasskeyOptions.Request(challenge, properties.rpId(), TIMEOUT_MS, "required", allowed);
        String flowToken = tokenService.issueFlowToken(use, username, challenge, FLOW_TTL, extraClaims);
        return new PasskeyOptions.LoginChallenge(flowToken, options);
    }

    /**
     * Verifica la firma de un reto de {@link #startAssertion} y actualiza el contador de la passkey.
     *
     * @return el usuario al que se emitio el reto
     * @throws PasskeyVerificationException si la passkey no es valida o no esta registrada
     * @throws TokenService.InvalidFlowTokenException si el reto no es de este uso, ha caducado o ya se uso
     */
    @Transactional
    public String verifyAssertion(PasskeyLoginRequest request, String use) {
        Jwt flow = tokenService.consumeFlowToken(request.flowToken(), use);
        return verifyAssertion(flow, request.credential());
    }

    /**
     * Verifica la firma con passkey del reto de un token ya consumido.
     *
     * @return el usuario al que se emitio el reto
     * @throws PasskeyVerificationException si la passkey no es valida o no esta registrada
     */
    @Transactional
    public String verifyAssertion(Jwt flow, JsonNode credential) {
        String use = flow.getClaimAsString(TokenService.CLAIM_USE);
        try {
            AuthenticationData data = webAuthnManager.parseAuthenticationResponseJSON(credential.toString());
            PasskeyCredential stored = repository.findByCredentialId(Base64UrlUtil.encodeToString(data.getCredentialId()))
                    .orElseThrow(() -> new PasskeyVerificationException("Passkey no registrada"));

            AuthenticationParameters parameters = new AuthenticationParameters(
                    serverProperty(flow), credentialRecord(stored), List.of(data.getCredentialId()), true, true);
            webAuthnManager.verify(data, parameters);

            AuthenticatorData<?> authenticatorData = data.getAuthenticatorData();
            stored.setSignCount(authenticatorData.getSignCount());
            stored.setBackupState(authenticatorData.isFlagBS());
            stored.setLastUsedAt(Instant.now());
            return flow.getSubject();
        } catch (WebAuthnException | JacksonException | IllegalArgumentException e) {
            log.warn("Passkey rechazada ({}): {}", use, e.getMessage());
            throw new PasskeyVerificationException(e.getMessage());
        }
    }

    // ---------- Alta ----------

    @Transactional(readOnly = true)
    public PasskeyOptions.RegistrationChallenge startRegistration(String username) {
        String challenge = newChallenge();
        PasskeyOptions.Creation options = new PasskeyOptions.Creation(
                challenge,
                new PasskeyOptions.RelyingParty(properties.rpId(), properties.rpName()),
                new PasskeyOptions.User(Base64UrlUtil.encodeToString(userHandle(username)), properties.rpName(), properties.rpName()),
                ALGORITHMS.stream().map(a -> new PasskeyOptions.PubKeyCredParam(PUBLIC_KEY, a.getValue())).toList(),
                TIMEOUT_MS,
                "none",
                new PasskeyOptions.AuthenticatorSelection("preferred", "required"),
                repository.findAll().stream().map(PasskeyService::descriptor).toList());
        String flowToken = tokenService.issueFlowToken(TokenService.USE_PASSKEY_REGISTRATION, username, challenge, FLOW_TTL);
        return new PasskeyOptions.RegistrationChallenge(flowToken, options);
    }

    @Transactional
    public PasskeyResponse register(String username, PasskeyRegistrationRequest request) {
        Jwt flow = tokenService.consumeFlowToken(request.flowToken(), TokenService.USE_PASSKEY_REGISTRATION);
        if (!username.equals(flow.getSubject())) {
            throw new TokenService.InvalidFlowTokenException();
        }
        RegistrationData data;
        try {
            data = webAuthnManager.parseRegistrationResponseJSON(request.credential().toString());
            List<PublicKeyCredentialParameters> algorithms = ALGORITHMS.stream()
                    .map(a -> new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, a)).toList();
            webAuthnManager.verify(data, new RegistrationParameters(serverProperty(flow), algorithms, true, true));
        } catch (WebAuthnException | JacksonException | IllegalArgumentException e) {
            log.warn("Alta de passkey rechazada: {}", e.getMessage());
            throw new BusinessException("No se ha podido verificar la passkey: " + e.getMessage());
        }

        AuthenticatorData<?> authenticatorData = data.getAttestationObject().getAuthenticatorData();
        AttestedCredentialData credentialData = authenticatorData.getAttestedCredentialData();
        String credentialId = Base64UrlUtil.encodeToString(credentialData.getCredentialId());
        if (repository.existsByCredentialId(credentialId)) {
            throw new BusinessException("Esta passkey ya esta registrada");
        }

        PasskeyCredential passkey = new PasskeyCredential();
        passkey.setCredentialId(credentialId);
        passkey.setName(request.name().strip());
        passkey.setAttestedCredentialData(credentialDataConverter.convert(credentialData));
        passkey.setSignCount(authenticatorData.getSignCount());
        passkey.setUvInitialized(authenticatorData.isFlagUV());
        passkey.setBackupEligible(authenticatorData.isFlagBE());
        passkey.setBackupState(authenticatorData.isFlagBS());
        if (data.getTransports() != null && !data.getTransports().isEmpty()) {
            passkey.setTransports(data.getTransports().stream().map(AuthenticatorTransport::getValue).sorted()
                    .collect(Collectors.joining(",")));
        }
        log.info("Passkey registrada: {}", passkey.getName());
        return PasskeyResponse.from(repository.save(passkey));
    }

    // ---------- Gestion ----------

    @Transactional(readOnly = true)
    public List<PasskeyResponse> list() {
        return repository.findAllByOrderByCreatedAtAsc().stream().map(PasskeyResponse::from).toList();
    }

    @Transactional
    public void delete(Long id) {
        PasskeyCredential passkey = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Passkey", id));
        repository.delete(passkey);
        log.info("Passkey eliminada: {}", passkey.getName());
    }

    // ---------- Utilidades ----------

    private ServerProperty serverProperty(Jwt flow) {
        byte[] challenge = Base64UrlUtil.decode(flow.getClaimAsString(TokenService.CLAIM_CHALLENGE));
        return new ServerProperty(origins, properties.rpId(), new DefaultChallenge(challenge));
    }

    private CredentialRecord credentialRecord(PasskeyCredential stored) {
        AttestedCredentialData credentialData = credentialDataConverter.convert(stored.getAttestedCredentialData());
        return new CredentialRecordImpl(new NoneAttestationStatement(), stored.isUvInitialized(),
                stored.isBackupEligible(), stored.isBackupState(), stored.getSignCount(), credentialData,
                new AuthenticationExtensionsAuthenticatorOutputs<>(), null, null, null);
    }

    private String newChallenge() {
        byte[] challenge = new byte[32];
        random.nextBytes(challenge);
        return Base64UrlUtil.encodeToString(challenge);
    }

    /** Identificador estable y opaco del usuario para WebAuthn (no revela el nombre de usuario). */
    private static byte[] userHandle(String username) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(username.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PasskeyOptions.Descriptor descriptor(PasskeyCredential c) {
        List<String> transports = c.getTransports() == null || c.getTransports().isBlank()
                ? null : Arrays.asList(c.getTransports().split(","));
        return new PasskeyOptions.Descriptor(PUBLIC_KEY, c.getCredentialId(), transports);
    }

    /** La passkey no supero la verificacion. */
    public static class PasskeyVerificationException extends RuntimeException {
        public PasskeyVerificationException(String reason) {
            super(reason);
        }
    }
}
