package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.repository.PasskeyCredentialRepository;
import com.eduoliva.portfolioapi.repository.TrustedDeviceRepository;
import com.jayway.jsonpath.JsonPath;
import com.webauthn4j.util.Base64UrlUtil;
import net.minidev.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dispositivo de confianza: tras un login completo se recuerda el navegador, y en el basta la passkey. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TrustedDeviceTests {

    private static final String FRONTEND = PasskeyTests.FRONTEND;
    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired MockMvc mvc;
    @Autowired PasskeyCredentialRepository passkeys;
    @Autowired TrustedDeviceRepository devices;

    @AfterEach
    void cleanUp() {
        devices.deleteAll();
        passkeys.deleteAll();
    }

    @Test
    void aRememberedBrowserEntersWithOnlyThePasskey() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = withPasskey(ip);
        KeyPair browserKey = newBrowserKey();

        String deviceId = rememberDevice(ip, iphone, browserKey);

        String options = deviceOptions(deviceId, ip).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PASSKEY_REQUIRED"))
                .andExpect(jsonPath("$.passkey.options.userVerification").value("required"))
                .andReturn().getResponse().getContentAsString();
        String done = deviceLogin(options, sign(browserKey, options), iphone.authenticate(json(options, "$.passkey.options")), ip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHENTICATED"))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(done, "$.token");
        mvc.perform(get("/api/accounts").header(HttpHeaders.AUTHORIZATION, bearer(token))).andExpect(status().isOk());

        String list = mvc.perform(get("/api/auth/devices").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(list, "$[0].name")).isEqualTo("iPhone");
        assertThat(JsonPath.<String>read(list, "$[0].deviceId")).isEqualTo(deviceId);
        assertThat(JsonPath.<Object>read(list, "$[0].lastUsedAt")).isNotNull();
    }

    @Test
    void thePasskeyAloneIsNotEnoughWithoutTheBrowserKey() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = withPasskey(ip);
        String deviceId = rememberDevice(ip, iphone, newBrowserKey());

        // Alguien con tu passkey (p. ej. sincronizada en otro aparato) pero sin la clave de ese navegador
        String options = deviceOptions(deviceId, ip).andReturn().getResponse().getContentAsString();
        deviceLogin(options, sign(newBrowserKey(), options), iphone.authenticate(json(options, "$.passkey.options")), ip)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void theBrowserKeyAloneIsNotEnoughWithoutThePasskey() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = withPasskey(ip);
        KeyPair browserKey = newBrowserKey();
        String deviceId = rememberDevice(ip, iphone, browserKey);

        String options = deviceOptions(deviceId, ip).andReturn().getResponse().getContentAsString();
        deviceLogin(options, sign(browserKey, options), "{\"id\":\"AAAA\",\"rawId\":\"AAAA\",\"type\":\"public-key\",\"response\":{}}", ip)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").doesNotExist());
    }

    @Test
    void theChallengeCanOnlyBeUsedOnceAndNotForTheNormalLogin() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = withPasskey(ip);
        KeyPair browserKey = newBrowserKey();
        String deviceId = rememberDevice(ip, iphone, browserKey);

        String options = deviceOptions(deviceId, ip).andReturn().getResponse().getContentAsString();
        String signature = sign(browserKey, options);
        String credential = iphone.authenticate(json(options, "$.passkey.options"));
        deviceLogin(options, signature, credential, ip).andExpect(status().isOk());
        deviceLogin(options, signature, credential, ip).andExpect(status().isUnauthorized());

        // El reto del login normal (tras la clave) no sirve para entrar sin clave
        String step1 = passwordStep(ip);
        deviceLogin(step1, sign(browserKey, step1), iphone.authenticate(json(step1, "$.passkey.options")), ip)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aForgottenOrExpiredBrowserNeedsThePasswordAgain() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = withPasskey(ip);
        String forgotten = rememberDevice(ip, iphone, newBrowserKey());
        String expired = rememberDevice(ip, iphone, newBrowserKey());

        String token = fullLogin(ip, iphone);
        Long id = devices.findByDeviceId(forgotten).orElseThrow().getId();
        mvc.perform(delete("/api/auth/devices/" + id).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());
        deviceOptions(forgotten, ip).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNTRUSTED_DEVICE"));

        var device = devices.findByDeviceId(expired).orElseThrow();
        device.setExpiresAt(Instant.now().minusSeconds(1));
        devices.save(device);
        deviceOptions(expired, ip).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNTRUSTED_DEVICE"));

        deviceOptions("inventado", newIp()).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNTRUSTED_DEVICE"));
    }

    @Test
    void anInvalidBrowserKeyIsRejectedWithoutSpendingTheChallenge() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = withPasskey(ip);

        String step1 = passwordStep(ip);
        String credential = iphone.authenticate(json(step1, "$.passkey.options"));
        passkeyLogin(step1, credential, "{\"name\":\"iPhone\",\"publicKey\":\"no-es-una-clave\"}", ip)
                .andExpect(status().isBadRequest());
        passkeyLogin(step1, credential, null, ip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustedDevice").doesNotExist());
    }

    @Test
    void managingDevicesRequiresAnAccessToken() throws Exception {
        mvc.perform(get("/api/auth/devices")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/auth/devices/1")).andExpect(status().isUnauthorized());
    }

    // ---------- Ayudas ----------

    /** Registra una passkey (aun sin passkeys, la clave sola da el token). */
    private EmulatedPasskeyDevice withPasskey(String ip) throws Exception {
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        String body = login(ip).andExpect(jsonPath("$.status").value("AUTHENTICATED")).andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");
        String optionsBody = mvc.perform(post("/api/auth/passkeys/registration-options").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String request = "{\"flowToken\":\"%s\",\"name\":\"iPhone\",\"credential\":%s}"
                .formatted(JsonPath.<String>read(optionsBody, "$.flowToken"), iphone.register(json(optionsBody, "$.options")));
        mvc.perform(post("/api/auth/passkeys").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated());
        return iphone;
    }

    /** Login completo (clave + passkey) pidiendo recordar el navegador; devuelve su deviceId. */
    private String rememberDevice(String ip, EmulatedPasskeyDevice iphone, KeyPair browserKey) throws Exception {
        String step1 = passwordStep(ip);
        String device = "{\"name\":\"iPhone\",\"publicKey\":\"%s\"}"
                .formatted(Base64.getEncoder().encodeToString(browserKey.getPublic().getEncoded()));
        String body = passkeyLogin(step1, iphone.authenticate(json(step1, "$.passkey.options")), device, ip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHENTICATED"))
                .andExpect(jsonPath("$.trustedDevice.expiresAt").exists())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.trustedDevice.deviceId");
    }

    private String fullLogin(String ip, EmulatedPasskeyDevice iphone) throws Exception {
        String step1 = passwordStep(ip);
        String body = passkeyLogin(step1, iphone.authenticate(json(step1, "$.passkey.options")), null, ip)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private String passwordStep(String ip) throws Exception {
        return login(ip).andExpect(jsonPath("$.status").value("PASSKEY_REQUIRED")).andReturn().getResponse().getContentAsString();
    }

    private ResultActions login(String ip) throws Exception {
        return mvc.perform(post("/api/auth/login").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"test-password\"}"));
    }

    private ResultActions passkeyLogin(String step1Body, String credential, String device, String ip) throws Exception {
        String request = "{\"flowToken\":\"%s\",\"credential\":%s%s}"
                .formatted(JsonPath.<String>read(step1Body, "$.passkey.flowToken"), credential, device == null ? "" : ",\"device\":" + device);
        return mvc.perform(post("/api/auth/login/passkey").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON).content(request));
    }

    private ResultActions deviceOptions(String deviceId, String ip) throws Exception {
        return mvc.perform(post("/api/auth/login/device/options").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON).content("{\"deviceId\":\"%s\"}".formatted(deviceId)));
    }

    private ResultActions deviceLogin(String optionsBody, String signature, String credential, String ip) throws Exception {
        String request = "{\"flowToken\":\"%s\",\"signature\":\"%s\",\"credential\":%s}"
                .formatted(JsonPath.<String>read(optionsBody, "$.passkey.flowToken"), signature, credential);
        return mvc.perform(post("/api/auth/login/device").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON).content(request));
    }

    /** Clave del navegador, como la que crea WebCrypto (ECDSA P-256). */
    private static KeyPair newBrowserKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    /** Firma del navegador sobre el reto, en el formato de WebCrypto (r||s). */
    private static String sign(KeyPair key, String optionsBody) throws Exception {
        String challenge = JsonPath.read(optionsBody, "$.passkey.options.challenge");
        Signature signer = Signature.getInstance("SHA256withECDSAinP1363Format");
        signer.initSign(key.getPrivate());
        signer.update(("portfolio-device-login:" + challenge).getBytes(StandardCharsets.UTF_8));
        return Base64UrlUtil.encodeToString(signer.sign());
    }

    private static String json(String body, String path) {
        return JsonPath.parse(body).read(path, JSONObject.class).toJSONString();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String newIp() {
        return "10.2.0." + NEXT_IP.getAndIncrement();
    }
}
