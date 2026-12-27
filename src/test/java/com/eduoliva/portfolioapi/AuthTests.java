package com.eduoliva.portfolioapi;

import com.eduoliva.portfolioapi.security.SecurityConfig;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Login con usuario y contrasena, JWT exigido en el resto de endpoints y bloqueo por intentos fallidos. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthTests {

    private static final String PROTECTED = "/api/accounts";
    /** Cada test usa su propia IP para que el bloqueo por intentos de uno no afecte a otro. */
    private static final AtomicInteger NEXT_IP = new AtomicInteger(1);

    @Autowired MockMvc mvc;
    @Autowired JwtEncoder jwtEncoder;

    @Test
    void endpointsRequireAToken() throws Exception {
        mvc.perform(get(PROTECTED)).andExpect(status().isUnauthorized());
    }

    @Test
    void validCredentialsReturnATokenThatOpensTheApi() throws Exception {
        String ip = newIp();
        String body = mvc.perform(login("test-user", "test-password", ip))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresAt").exists())
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(body, "$.token");

        mvc.perform(get(PROTECTED).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void wrongUserOrPasswordIsRejected() throws Exception {
        String ip = newIp();
        mvc.perform(login("test-user", "otra", ip)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.token").doesNotExist());
        mvc.perform(login("otro", "test-password", ip)).andExpect(status().isUnauthorized());
    }

    @Test
    void tooManyFailuresBlockTheIpEvenWithTheRightPassword() throws Exception {
        String ip = newIp();
        for (int i = 0; i < 3; i++) { // app.auth.max-failed-attempts=3 en los tests
            mvc.perform(login("test-user", "mal", ip)).andExpect(status().isUnauthorized());
        }
        mvc.perform(login("test-user", "test-password", ip))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        // Otra IP no queda afectada
        mvc.perform(login("test-user", "test-password", newIp())).andExpect(status().isOk());
    }

    @Test
    void tamperedExpiredOrForeignTokensAreRejected() throws Exception {
        Instant now = Instant.now();
        String valid = token(SecurityConfig.TOKEN_ISSUER, now.minusSeconds(60), now.plusSeconds(600));
        String tampered = valid.substring(0, valid.length() - 2) + (valid.endsWith("AA") ? "BB" : "AA");
        String expired = token(SecurityConfig.TOKEN_ISSUER, now.minusSeconds(7200), now.minusSeconds(3600));
        String otherIssuer = token("otro-emisor", now.minusSeconds(60), now.plusSeconds(600));

        mvc.perform(get(PROTECTED).header(HttpHeaders.AUTHORIZATION, "Bearer " + valid)).andExpect(status().isOk());
        for (String bad : new String[]{tampered, expired, otherIssuer, "no-es-un-jwt"}) {
            mvc.perform(get(PROTECTED).header(HttpHeaders.AUTHORIZATION, "Bearer " + bad))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void corsPreflightFromTheFrontendIsAllowedWithoutToken() throws Exception {
        mvc.perform(options(PROTECTED)
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));

        mvc.perform(options(PROTECTED)
                        .header(HttpHeaders.ORIGIN, "https://otro-sitio.com")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }

    private MockHttpServletRequestBuilder login(String username, String password, String ip) {
        return post("/api/auth/login")
                .with(fromIp(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}");
    }

    private String token(String issuer, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer).subject("test-user").issuedAt(issuedAt).expiresAt(expiresAt).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static String newIp() {
        return "10.0.0." + NEXT_IP.getAndIncrement();
    }

    private static RequestPostProcessor fromIp(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}
