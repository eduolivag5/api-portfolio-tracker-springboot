package com.eduoliva.portfolioapi;

import com.jayway.jsonpath.JsonPath;
import com.webauthn4j.data.AttestationConveyancePreference;
import com.webauthn4j.data.AuthenticatorAssertionResponse;
import com.webauthn4j.data.AuthenticatorAttestationResponse;
import com.webauthn4j.data.AuthenticatorSelectionCriteria;
import com.webauthn4j.data.PublicKeyCredential;
import com.webauthn4j.data.PublicKeyCredentialCreationOptions;
import com.webauthn4j.data.PublicKeyCredentialDescriptor;
import com.webauthn4j.data.PublicKeyCredentialParameters;
import com.webauthn4j.data.PublicKeyCredentialRequestOptions;
import com.webauthn4j.data.PublicKeyCredentialRpEntity;
import com.webauthn4j.data.PublicKeyCredentialType;
import com.webauthn4j.data.PublicKeyCredentialUserEntity;
import com.webauthn4j.data.ResidentKeyRequirement;
import com.webauthn4j.data.UserVerificationRequirement;
import com.webauthn4j.data.attestation.statement.COSEAlgorithmIdentifier;
import com.webauthn4j.data.client.Origin;
import com.webauthn4j.data.client.challenge.DefaultChallenge;
import com.webauthn4j.data.extension.client.AuthenticationExtensionClientOutput;
import com.webauthn4j.data.extension.client.AuthenticationExtensionsClientInputs;
import com.webauthn4j.data.extension.client.RegistrationExtensionClientOutput;
import com.webauthn4j.test.authenticator.webauthn.NoneAttestationAuthenticator;
import com.webauthn4j.test.authenticator.webauthn.WebAuthnAuthenticatorAdaptor;
import com.webauthn4j.test.client.ClientPlatform;
import com.webauthn4j.util.Base64UrlUtil;

import java.util.List;
import java.util.Map;

/**
 * Dispositivo con passkey emulado (como un iPhone con Face ID) para los tests: recibe las opciones
 * que da la API y devuelve la credencial en el mismo formato JSON que envia el navegador.
 */
class EmulatedPasskeyDevice {

    private final ClientPlatform platform;

    EmulatedPasskeyDevice(String origin) {
        this.platform = new ClientPlatform(new Origin(origin), new WebAuthnAuthenticatorAdaptor(new NoneAttestationAuthenticator()));
    }

    /** Simula que la web se abre desde otro dominio (p. ej. una pagina de phishing). */
    void openFrom(String origin) {
        platform.setOrigin(new Origin(origin));
    }

    /** Crea una passkey con las opciones de POST /api/auth/passkeys/registration-options ($.options). */
    String register(String optionsJson) {
        Map<String, Object> rp = JsonPath.read(optionsJson, "$.rp");
        Map<String, Object> user = JsonPath.read(optionsJson, "$.user");
        PublicKeyCredentialCreationOptions options = new PublicKeyCredentialCreationOptions(
                new PublicKeyCredentialRpEntity((String) rp.get("id"), (String) rp.get("name")),
                new PublicKeyCredentialUserEntity(Base64UrlUtil.decode((String) user.get("id")),
                        (String) user.get("name"), (String) user.get("displayName")),
                new DefaultChallenge(Base64UrlUtil.decode(JsonPath.<String>read(optionsJson, "$.challenge"))),
                List.of(new PublicKeyCredentialParameters(PublicKeyCredentialType.PUBLIC_KEY, COSEAlgorithmIdentifier.ES256)),
                60_000L,
                List.of(),
                new AuthenticatorSelectionCriteria(null, ResidentKeyRequirement.PREFERRED, UserVerificationRequirement.REQUIRED),
                AttestationConveyancePreference.NONE,
                new AuthenticationExtensionsClientInputs<>());
        PublicKeyCredential<AuthenticatorAttestationResponse, RegistrationExtensionClientOutput> credential = platform.create(options);
        AuthenticatorAttestationResponse response = credential.getResponse();
        return """
                {"id":"%s","rawId":"%s","type":"public-key","clientExtensionResults":{},
                 "response":{"clientDataJSON":"%s","attestationObject":"%s","transports":["internal"]}}"""
                .formatted(credential.getId(), Base64UrlUtil.encodeToString(credential.getRawId()),
                        Base64UrlUtil.encodeToString(response.getClientDataJSON()),
                        Base64UrlUtil.encodeToString(response.getAttestationObject()));
    }

    /** Firma el reto del login con las opciones de PASSKEY_REQUIRED ($.passkey.options). */
    String authenticate(String optionsJson) {
        List<String> allowed = JsonPath.read(optionsJson, "$.allowCredentials[*].id");
        PublicKeyCredentialRequestOptions options = new PublicKeyCredentialRequestOptions(
                new DefaultChallenge(Base64UrlUtil.decode(JsonPath.<String>read(optionsJson, "$.challenge"))),
                60_000L,
                JsonPath.read(optionsJson, "$.rpId"),
                allowed.stream().map(id -> new PublicKeyCredentialDescriptor(
                        PublicKeyCredentialType.PUBLIC_KEY, Base64UrlUtil.decode(id), null)).toList(),
                UserVerificationRequirement.REQUIRED,
                new AuthenticationExtensionsClientInputs<>());
        PublicKeyCredential<AuthenticatorAssertionResponse, AuthenticationExtensionClientOutput> credential = platform.get(options);
        AuthenticatorAssertionResponse response = credential.getResponse();
        String userHandle = response.getUserHandle() == null ? "" :
                ",\"userHandle\":\"" + Base64UrlUtil.encodeToString(response.getUserHandle()) + "\"";
        return """
                {"id":"%s","rawId":"%s","type":"public-key","clientExtensionResults":{},
                 "response":{"clientDataJSON":"%s","authenticatorData":"%s","signature":"%s"%s}}"""
                .formatted(credential.getId(), Base64UrlUtil.encodeToString(credential.getRawId()),
                        Base64UrlUtil.encodeToString(response.getClientDataJSON()),
                        Base64UrlUtil.encodeToString(response.getAuthenticatorData()),
                        Base64UrlUtil.encodeToString(response.getSignature()), userHandle);
    }
}
