package com.roomscanner.provider;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.rating.RatingApi;
import com.roomscanner.provider.rating.RatingSummary;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs against a small CP that answers with the contract's own examples. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RatingTests {
    private static final Path FIXTURES = Path.of("..", "tools", "fake-cp", "fixtures");
    private static final KeyPair KEYS = newKeys();
    private static final HttpServer CP = startCp();

    private record CpRequest(String target, String pass, String body) {}
    private static final List<CpRequest> requests = Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean cpDown;
    private static volatile String ratingsReply;

    @Autowired MockMvc mvc;
    @Autowired RatingApi ratings;
    @Autowired StringRedisTemplate cache;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void cpSettings(DynamicPropertyRegistry registry) {
        registry.add("app.cp.mock-enabled", () -> "false");
        registry.add("app.cp.base-url", () -> "http://127.0.0.1:" + CP.getAddress().getPort() + "/partner/v1");
        registry.add("app.cp.pp-private-key",
                () -> Base64.getEncoder().encodeToString(KEYS.getPrivate().getEncoded()));
    }

    @BeforeEach
    void reset() throws IOException {
        requests.clear();
        cpDown = false;
        ratingsReply = Files.readString(FIXTURES.resolve("ratings.json"));
        cache.delete(cache.keys("rating*"));
    }

    @AfterAll
    static void stopCp() { CP.stop(0); }

    @Test
    void showsCpFiguresUnchangedWithPercentagesByStarGroup() throws Exception {
        String reply = mvc.perform(get("/api/v1/ratings").with(receptionist("provider-12")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savedAt").isString())
                .andExpect(jsonPath("$.presetFeedback[0].starGroup").value("4-5"))
                // 6 of the 10 reviews in the group, not 6 of all 20 (D16).
                .andExpect(jsonPath("$.presetFeedback[0].percentage").value(60))
                .andReturn().getResponse().getContentAsString();

        JsonNode shown = json.readTree(reply);
        JsonNode sent = json.readTree(ratingsReply);
        for (String field : List.of("reviewCount", "overall", "subcategories", "presetFeedback")) {
            assertThat(shown.get(field)).as(field).isEqualTo(sent.get(field));
        }
    }

    @Test
    void sendsOurSignedOneMinutePassToCp() {
        ratings.getStatistics("provider-12");
        ratings.getSummaries(List.of("provider-12"));

        assertThat(requests).extracting(CpRequest::target).containsExactly(
                "GET /partner/v1/providers/provider-12/ratings?includeComments=false",
                "POST /partner/v1/rating-summaries/batch");
        var decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) KEYS.getPublic()).build();
        for (CpRequest request : requests) {
            var pass = decoder.decode(request.pass());
            assertThat(pass.getClaimAsString("iss")).isEqualTo("PP_SERVICE");
            assertThat(pass.getAudience()).containsExactly("CP_SERVICE");
            assertThat(pass.getClaimAsString("scope")).isEqualTo("PP_SERVICE");
            assertThat(Duration.between(pass.getIssuedAt(), pass.getExpiresAt())).isEqualTo(Duration.ofMinutes(1));
        }
    }

    @Test
    void asksCpOnceInTenMinutesForTheSameStatistics() {
        var first = ratings.getStatistics("provider-12");
        cpDown = true;

        assertThat(ratings.getStatistics("provider-12")).isEqualTo(first);
        assertThat(requests).hasSize(1);
        assertThat(cache.getExpire("rating-stats:provider-12")).isBetween(1L, 600L);
    }

    @Test
    void keepsNoDataAsNullInsteadOfZero() throws Exception {
        ratingsReply = """
                {"providerId":"provider-13","reviewCount":0,"overall":{"average":null,"ratingCount":0},
                 "subcategories":{"service":{"average":null,"ratingCount":0},
                  "friendliness":{"average":null,"ratingCount":0},"room":{"average":null,"ratingCount":0}},
                 "presetFeedback":[{"subcategory":"room","optionId":"o","starGroup":"3","label":"Small room",
                  "count":0,"percentage":null}],"comments":[],"nextCursor":null}""";

        for (int visit = 0; visit < 2; visit++) { // from CP, then from the cache
            mvc.perform(get("/api/v1/ratings").with(receptionist("provider-13")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reviewCount").value(0))
                    .andExpect(jsonPath("$.overall.average").isEmpty())
                    .andExpect(jsonPath("$.presetFeedback[0].percentage").isEmpty());
        }
    }

    @Test
    void saysCpIsNotRespondingAndRecoversWhenItIsBack() throws Exception {
        cpDown = true;
        mvc.perform(get("/api/v1/ratings").with(receptionist("provider-12")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Customer Portal isn't responding right now."));

        cpDown = false;
        mvc.perform(get("/api/v1/ratings").with(receptionist("provider-12"))).andExpect(status().isOk());
    }

    @Test
    void readsCommentsPageByPageWithoutCachingThem() throws Exception {
        for (int visit = 0; visit < 2; visit++) {
            mvc.perform(get("/api/v1/ratings/comments").param("cursor", "a+b&limit=1")
                            .with(receptionist("provider-12")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.comments[0].reviewerDisplayName").value("du***"))
                    .andExpect(jsonPath("$.nextCursor").isEmpty());
        }

        assertThat(requests).hasSize(2);
        assertThat(requests.get(0).target()).endsWith("&limit=10&cursor=a%2Bb%26limit%3D1");
    }

    @Test
    void onlyALoggedInReceptionistSeesRatings() throws Exception {
        for (String path : List.of("/api/v1/ratings", "/api/v1/ratings/comments")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).with(user("customer").roles("CUSTOMER"))).andExpect(status().isForbidden());
        }
        assertThat(requests).isEmpty();
    }

    @Test
    void asksForManyRatingsInBatchesOfFiftyAndOnlyForMissingOnes() throws Exception {
        assertThat(ratings.getSummaries(List.of("p-0"))).containsOnlyKeys("p-0");
        requests.clear();
        List<String> ids = IntStream.rangeClosed(0, 60).mapToObj(i -> "p-" + i).collect(Collectors.toList());
        ids.add("p-1"); // a duplicate would make CP refuse the request

        var found = ratings.getSummaries(ids);

        assertThat(found).hasSize(61).containsEntry("p-7", new RatingSummary("p-7", null, 0));
        assertThat(requests).hasSize(2);
        assertThat(json.readTree(requests.get(0).body()).get("providerIds")).hasSize(50);
        assertThat(json.readTree(requests.get(1).body()).get("providerIds")).hasSize(10);

        ratings.getSummaries(ids); // providers without reviews are cached too
        assertThat(requests).hasSize(2);
        assertThat(cache.getExpire("rating:p-7")).isBetween(1L, 600L);
    }

    @Test
    void leavesOutUnknownRatingsWhenCpIsDown() {
        ratings.getSummaries(List.of("provider-12"));
        cpDown = true;

        assertThat(ratings.getSummaries(List.of("provider-12", "provider-13")))
                .containsOnlyKeys("provider-12");
    }

    private static RequestPostProcessor receptionist(String providerId) {
        return user(providerId).roles("RECEPTIONIST");
    }

    private static KeyPair newKeys() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static HttpServer startCp() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/partner/v1/", RatingTests::answer);
            server.start();
            return server;
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void answer(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String pass = exchange.getRequestHeaders().getFirst("Authorization").replaceFirst("^Bearer ", "");
        requests.add(new CpRequest(exchange.getRequestMethod() + " " + exchange.getRequestURI(), pass, body));
        String reply = ratingsReply;
        if (exchange.getRequestMethod().equals("POST")) {
            var mapper = new ObjectMapper();
            var summaries = mapper.createArrayNode();
            for (JsonNode id : mapper.readTree(body).get("providerIds")) {
                summaries.addObject().put("providerId", id.asText()).putNull("overallRating").put("reviewCount", 0);
            }
            reply = mapper.createObjectNode().set("summaries", summaries).toString();
        }
        byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(cpDown ? 503 : 200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
