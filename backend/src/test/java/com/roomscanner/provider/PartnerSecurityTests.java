package com.roomscanner.provider;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PartnerSecurityTests {
    private static final KeyPair CP_KEYS = newKeys(); // the test plays CP
    @Autowired MockMvc mvc;

    @DynamicPropertySource
    static void givePpTheCpPublicKey(DynamicPropertyRegistry registry) {
        registry.add("app.cp.public-key", () -> "-----BEGIN PUBLIC KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(CP_KEYS.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----");
    }

    @Test
    void letsCpSearchWithAValidPass() throws Exception {
        search(sign(CP_KEYS, validPass().build())).andExpect(status().isOk());
    }

    @Test
    void refusesARequestWithoutAPass() throws Exception {
        expectUnauthorized(mvc.perform(post("/partner/v1/providers/search")
                .contentType(MediaType.APPLICATION_JSON).content("{}")));
    }

    @Test
    void refusesAPassSignedWithAnotherKey() throws Exception {
        expectUnauthorized(search(sign(newKeys(), validPass().build())));
    }

    @Test
    void refusesAPassFromAnotherSender() throws Exception {
        expectUnauthorized(search(sign(CP_KEYS, validPass().issuer("PP_SERVICE").build())));
    }

    @Test
    void refusesAPassMeantForSomeoneElse() throws Exception {
        expectUnauthorized(search(sign(CP_KEYS, validPass().audience("CP_SERVICE").build())));
    }

    @Test
    void refusesAnExpiredPass() throws Exception {
        Date twoMinutesAgo = Date.from(Instant.now().minusSeconds(120));
        expectUnauthorized(search(sign(CP_KEYS, validPass().expirationTime(twoMinutesAgo).build())));
    }

    @Test
    void refusesAPassThatNeverExpires() throws Exception {
        expectUnauthorized(search(sign(CP_KEYS, validPass().expirationTime(null).build())));
    }

    @Test
    void refusesAPassWithoutPermission() throws Exception {
        search(sign(CP_KEYS, validPass().claim("scope", "SOMETHING_ELSE").build()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void roomPathsNeedAValidPass() throws Exception {
        String pass = "Bearer " + sign(CP_KEYS, validPass().build());
        for (String path : new String[] {"/partner/v1/branches/branch-03/rooms", "/partner/v1/rooms/room-101"}) {
            expectUnauthorized(mvc.perform(get(path)));
            // Past the door: the ID is unknown, so 404 and not 401 or 403.
            mvc.perform(get(path).header("Authorization", pass)).andExpect(status().isNotFound());
        }
    }

    @Test
    void cpPassDoesNotOpenOtherPaths() throws Exception {
        String pass = "Bearer " + sign(CP_KEYS, validPass().build());
        mvc.perform(get("/partner/v1/bookings").header("Authorization", pass)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/branches").header("Authorization", pass)).andExpect(status().isUnauthorized());
    }

    private void expectUnauthorized(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    private ResultActions search(String pass) throws Exception {
        return mvc.perform(post("/partner/v1/providers/search").header("Authorization", "Bearer " + pass)
                .contentType(MediaType.APPLICATION_JSON).content("{\"city\": \"Boston\", \"country\": \"US\"}"));
    }

    private static JWTClaimsSet.Builder validPass() {
        return new JWTClaimsSet.Builder().issuer("CP_SERVICE").audience("PP_SERVICE")
                .claim("scope", "CP_SERVICE").expirationTime(Date.from(Instant.now().plusSeconds(60)));
    }

    private static String sign(KeyPair keys, JWTClaimsSet claims) throws Exception {
        SignedJWT pass = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        pass.sign(new RSASSASigner(keys.getPrivate()));
        return pass.serialize();
    }

    private static KeyPair newKeys() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
