package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.entity.PasskeyCredential;
import com.eduoliva.portfolioapi.repository.PasskeyCredentialRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Rescate (AUTH_PASSKEY_RECOVERY=true): si se pierden las passkeys, se entra solo con la contrasena. */
@SpringBootTest(properties = "app.auth.passkey-recovery=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasskeyRecoveryTests {

    @Autowired MockMvc mvc;
    @Autowired PasskeyCredentialRepository passkeys;

    @AfterEach
    void removePasskeys() {
        passkeys.deleteAll();
    }

    @Test
    void recoveryModeSkipsThePasskey() throws Exception {
        PasskeyCredential lost = new PasskeyCredential();
        lost.setCredentialId("passkey-perdida");
        lost.setName("iPhone perdido");
        lost.setAttestedCredentialData(new byte[]{1});
        passkeys.save(lost);

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"test-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUTHENTICATED"))
                .andExpect(jsonPath("$.token").exists());
    }

    @Test
    void recoveryModeAllowsRegisteringANewPasskeyWithoutTheLostOne() throws Exception {
        PasskeyCredential lost = new PasskeyCredential();
        lost.setCredentialId("passkey-perdida-2");
        lost.setName("iPhone perdido");
        lost.setAttestedCredentialData(new byte[]{1});
        passkeys.save(lost);

        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"test-password\"}"))
                .andReturn().getResponse().getContentAsString();
        String token = com.jayway.jsonpath.JsonPath.read(body, "$.token");

        mvc.perform(post("/api/auth/step-up/options").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("GRANTED"));
        mvc.perform(post("/api/auth/passkeys/registration-options").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
}
