package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.repository.PasskeyCredentialRepository;
import com.jayway.jsonpath.JsonPath;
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

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Passkey (Face ID...) como segundo factor: en cuanto hay una registrada, la contrasena sola no basta. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasskeyTests {

    /** Origen del frontend en los tests (valores por defecto de app.webauthn: localhost). */
    static final String FRONTEND = "http://localhost:5173";
    private static final String STEP_UP = "X-Step-Up";
    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired MockMvc mvc;
    @Autowired PasskeyCredentialRepository passkeys;

    @AfterEach
    void removePasskeys() {
        passkeys.deleteAll(); // el resto de tests (mismo contexto y BD) entran solo con contrasena
    }

    @Test
    void onceRegisteredThePasswordAloneIsNotEnough() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        register(passwordLogin(ip), iphone, "iPhone");

        String step1 = login(ip).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PASSKEY_REQUIRED"))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.passkey.options.userVerification").value("required"))
                .andReturn().getResponse().getContentAsString();

        String step2 = passkeyLogin(step1, iphone.authenticate(json(step1, "$.passkey.options")), ip)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHENTICATED"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/accounts").header(HttpHeaders.AUTHORIZATION, bearer(JsonPath.read(step2, "$.token"))))
                .andExpect(status().isOk());

        String list = mvc.perform(get("/api/auth/passkeys").header(HttpHeaders.AUTHORIZATION, bearer(JsonPath.read(step2, "$.token"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<String>read(list, "$[0].name")).isEqualTo("iPhone");
        assertThat(JsonPath.<Object>read(list, "$[0].lastUsedAt")).isNotNull();
    }

    @Test
    void theChallengeCanOnlyBeUsedOnce() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        register(passwordLogin(ip), iphone, "iPhone");

        String step1 = login(ip).andReturn().getResponse().getContentAsString();
        String signed = iphone.authenticate(json(step1, "$.passkey.options"));
        passkeyLogin(step1, signed, ip).andExpect(status().isOk());
        passkeyLogin(step1, signed, ip).andExpect(status().isUnauthorized());
    }

    @Test
    void aPasskeyUsedFromAnotherSiteIsRejected() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        register(passwordLogin(ip), iphone, "iPhone");

        // Una web falsa que imita la tuya no puede reutilizar la firma: el navegador la marca con su dominio
        String step1 = login(ip).andReturn().getResponse().getContentAsString();
        iphone.openFrom("https://phishing.example");
        passkeyLogin(step1, iphone.authenticate(json(step1, "$.passkey.options")), ip)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aTamperedOrForgedResponseIsRejected() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        register(passwordLogin(ip), iphone, "iPhone");

        // Firma de otro reto: la de un login anterior no vale para el siguiente
        String oldStep = login(ip).andReturn().getResponse().getContentAsString();
        String oldSignature = iphone.authenticate(json(oldStep, "$.passkey.options"));
        String newStep = login(ip).andReturn().getResponse().getContentAsString();
        passkeyLogin(newStep, oldSignature, ip).andExpect(status().isUnauthorized());

        // Respuesta inventada
        String forgedStep = login(ip).andReturn().getResponse().getContentAsString();
        passkeyLogin(forgedStep, "{\"id\":\"AAAA\",\"rawId\":\"AAAA\",\"type\":\"public-key\",\"response\":{}}", ip)
                .andExpect(status().isUnauthorized());
    }

    @Test
    void managingPasskeysRequiresAnAccessToken() throws Exception {
        mvc.perform(get("/api/auth/passkeys")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/passkeys/registration-options")).andExpect(status().isUnauthorized());
    }

    @Test
    void deletingThePasskeyGoesBackToPasswordOnly() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        String token = passwordLogin(ip);
        String created = register(token, iphone, "iPhone");
        Integer id = JsonPath.read(created, "$.id");

        mvc.perform(delete("/api/auth/passkeys/" + id).header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .header(STEP_UP, stepUp(token, iphone)))
                .andExpect(status().isNoContent());
        login(ip).andExpect(jsonPath("$.status").value("AUTHENTICATED"));
    }

    // ---------- Confirmar acciones sensibles con la passkey (step-up) ----------

    @Test
    void addingAnotherPasskeyRequiresConfirmingWithAnExistingOne() throws Exception {
        String ip = newIp();
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        String token = passwordLogin(ip);
        register(token, iphone, "iPhone"); // la primera solo necesita la sesion

        // Con la sesion sola (p. ej. un token robado) ya no se puede anadir otra
        mvc.perform(post("/api/auth/passkeys/registration-options").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden());

        // Confirmando con la del iPhone, si
        EmulatedPasskeyDevice mac = new EmulatedPasskeyDevice(FRONTEND);
        register(token, mac, "Mac", stepUp(token, iphone));
        assertThat(passkeys.count()).isEqualTo(2);
    }

    @Test
    void deletingAPasskeyRequiresConfirmingWithOne() throws Exception {
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        String token = passwordLogin(newIp());
        Integer id = JsonPath.read(register(token, iphone, "iPhone"), "$.id");

        mvc.perform(delete("/api/auth/passkeys/" + id).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/auth/passkeys/" + id).header(HttpHeaders.AUTHORIZATION, bearer(token)).header(STEP_UP, "inventado"))
                .andExpect(status().isForbidden());
        assertThat(passkeys.count()).isEqualTo(1);
    }

    @Test
    void aConfirmationIsValidForASingleAction() throws Exception {
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        String token = passwordLogin(newIp());
        register(token, iphone, "iPhone");

        String confirmation = stepUp(token, iphone);
        mvc.perform(post("/api/auth/passkeys/registration-options").header(HttpHeaders.AUTHORIZATION, bearer(token)).header(STEP_UP, confirmation))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/passkeys/registration-options").header(HttpHeaders.AUTHORIZATION, bearer(token)).header(STEP_UP, confirmation))
                .andExpect(status().isForbidden());
    }

    @Test
    void aForgedConfirmationIsRejected() throws Exception {
        EmulatedPasskeyDevice iphone = new EmulatedPasskeyDevice(FRONTEND);
        String token = passwordLogin(newIp());
        register(token, iphone, "iPhone");

        String start = mvc.perform(post("/api/auth/step-up/options").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PASSKEY_REQUIRED"))
                .andExpect(jsonPath("$.stepUpToken").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String forged = "{\"flowToken\":\"%s\",\"credential\":{\"id\":\"AAAA\",\"rawId\":\"AAAA\",\"type\":\"public-key\",\"response\":{}}}"
                .formatted(JsonPath.<String>read(start, "$.passkey.flowToken"));
        mvc.perform(post("/api/auth/step-up").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(forged))
                .andExpect(status().isForbidden());

        // El reto del login no sirve para confirmar (ni al reves): cada uno va marcado con su uso
        String loginStep = login(newIp()).andReturn().getResponse().getContentAsString();
        String signed = "{\"flowToken\":\"%s\",\"credential\":%s}"
                .formatted(JsonPath.<String>read(loginStep, "$.passkey.flowToken"), iphone.authenticate(json(loginStep, "$.passkey.options")));
        mvc.perform(post("/api/auth/step-up").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(signed))
                .andExpect(status().isForbidden());
    }

    @Test
    void stepUpNeedsAnAccessToken() throws Exception {
        mvc.perform(post("/api/auth/step-up/options")).andExpect(status().isUnauthorized());
    }

    // ---------- Ayudas ----------

    /** Login solo con contrasena (sin passkeys registradas todavia): devuelve el token de acceso. */
    private String passwordLogin(String ip) throws Exception {
        String body = login(ip).andExpect(jsonPath("$.status").value("AUTHENTICATED"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    /** Registra la primera passkey (sin confirmacion previa); devuelve la passkey creada. */
    private String register(String token, EmulatedPasskeyDevice device, String name) throws Exception {
        return register(token, device, name, null);
    }

    /** Registra una passkey del dispositivo con el token dado y, si hace falta, la confirmacion; devuelve la passkey creada. */
    private String register(String token, EmulatedPasskeyDevice device, String name, String stepUpToken) throws Exception {
        var optionsRequest = post("/api/auth/passkeys/registration-options").header(HttpHeaders.AUTHORIZATION, bearer(token));
        if (stepUpToken != null) optionsRequest.header(STEP_UP, stepUpToken);
        String optionsBody = mvc.perform(optionsRequest)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String credential = device.register(json(optionsBody, "$.options"));
        String request = "{\"flowToken\":\"%s\",\"name\":\"%s\",\"credential\":%s}"
                .formatted(JsonPath.<String>read(optionsBody, "$.flowToken"), name, credential);
        return mvc.perform(post("/api/auth/passkeys").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    /** Confirma con la passkey del dispositivo y devuelve el token para la cabecera X-Step-Up. */
    private String stepUp(String token, EmulatedPasskeyDevice device) throws Exception {
        String start = mvc.perform(post("/api/auth/step-up/options").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String request = "{\"flowToken\":\"%s\",\"credential\":%s}"
                .formatted(JsonPath.<String>read(start, "$.passkey.flowToken"), device.authenticate(json(start, "$.passkey.options")));
        String done = mvc.perform(post("/api/auth/step-up").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GRANTED"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(done, "$.stepUpToken");
    }

    private ResultActions login(String ip) throws Exception {
        return mvc.perform(post("/api/auth/login").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"test-password\"}"));
    }

    private ResultActions passkeyLogin(String step1Body, String credential, String ip) throws Exception {
        String request = "{\"flowToken\":\"%s\",\"credential\":%s}"
                .formatted(JsonPath.<String>read(step1Body, "$.passkey.flowToken"), credential);
        return mvc.perform(post("/api/auth/login/passkey").with(r -> { r.setRemoteAddr(ip); return r; })
                .contentType(MediaType.APPLICATION_JSON).content(request));
    }

    /** Fragmento de una respuesta JSON, otra vez como JSON. */
    private static String json(String body, String path) {
        return JsonPath.parse(body).read(path, JSONObject.class).toJSONString();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static String newIp() {
        return "10.1.0." + NEXT_IP.getAndIncrement();
    }
}
