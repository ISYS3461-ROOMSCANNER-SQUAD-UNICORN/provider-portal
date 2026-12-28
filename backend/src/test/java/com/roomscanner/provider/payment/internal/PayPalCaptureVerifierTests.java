package com.roomscanner.provider.payment.internal;

import com.roomscanner.provider.TestInfrastructure;
import com.roomscanner.provider.payment.CaptureVerifier;
import com.roomscanner.provider.payment.CaptureVerifier.Capture;
import com.roomscanner.provider.payment.PaymentUnavailableException;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Runs against a small stand-in for PayPal that only accepts the hotel's own keys. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestInfrastructure.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PayPalCaptureVerifierTests {
    private static final String SECRET = Base64.getEncoder().encodeToString(new byte[32]);
    private static volatile String order;
    private static volatile int orderStatus;
    private static volatile int calls;
    private static final HttpServer PAYPAL = startPayPal();

    @Autowired CaptureVerifier payments;
    @Autowired PayPalKeyCipher cipher;
    @Autowired @Qualifier("mainJdbcTemplate") JdbcTemplate main;
    private final UUID hotel = UUID.randomUUID();
    private final String merchant = "M-" + hotel;

    @DynamicPropertySource
    static void useTheStandIn(DynamicPropertyRegistry registry) {
        registry.add("app.payment.paypal-url", () -> "http://127.0.0.1:" + PAYPAL.getAddress().getPort());
        registry.add("app.payment.keys-secret", () -> SECRET);
    }

    @AfterAll
    static void stopPayPal() { PAYPAL.stop(0); }

    @BeforeEach
    void aPaidOrder() {
        saveKeys("hotel-id", "hotel-secret");
        order = order(merchant, "COMPLETED", "216.00", "USD");
        orderStatus = 200;
        calls = 0;
    }

    @Test
    void readsARealPaymentToThisHotel() {
        assertThat(payments.verify(hotel, "CAP-1", "ORDER-1"))
                .contains(new Capture("US-quote", "BUYER-1", 21600, "USD"));
    }

    @Test
    void reportsTheAmountAndCurrencyReallyPaid() {
        order = order(merchant, "COMPLETED", "7.5", "CAD");
        assertThat(payments.verify(hotel, "CAP-1", "ORDER-1"))
                .contains(new Capture("US-quote", "BUYER-1", 750, "CAD"));
    }

    @Test
    void refusesAPaymentThatIsNotInTheOrder() {
        assertThat(payments.verify(hotel, "CAP-2", "ORDER-1")).isEmpty();
    }

    @Test
    void refusesAPaymentToAnotherHotel() {
        order = order("M-another", "COMPLETED", "216.00", "USD");
        assertThat(payments.verify(hotel, "CAP-1", "ORDER-1")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "DECLINED", "REFUNDED", "PARTIALLY_REFUNDED", "FAILED"})
    void refusesAPaymentThatIsNotComplete(String status) {
        order = order(merchant, status, "216.00", "USD");
        assertThat(payments.verify(hotel, "CAP-1", "ORDER-1")).isEmpty();
    }

    @Test
    void refusesAnOrderNobodyPaid() {
        order = "{\"id\": \"ORDER-1\", \"purchase_units\": [{\"payee\": {\"merchant_id\": \"%s\"}}]}".formatted(merchant);
        assertThat(payments.verify(hotel, "CAP-1", "ORDER-1")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {403, 404, 422})
    void refusesAnOrderPayPalDoesNotShowThisHotel(int status) {
        orderStatus = status;
        assertThat(payments.verify(hotel, "CAP-1", "ORDER-1")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"..", "../../v1/other", "a b", "order?x=1"})
    void neverSendsAStrangeOrderIdToPayPal(String orderId) {
        assertThat(payments.verify(hotel, "CAP-1", orderId)).isEmpty();
        assertThat(calls).isZero();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 429, 500, 503})
    void isNotSureWhenPayPalHasAProblem(int status) {
        orderStatus = status;
        assertNotSure(hotel);
    }

    @Test
    void isNotSureWhenPayPalRefusesTheHotelsKeys() {
        saveKeys("hotel-id", "old-secret");
        assertNotSure(hotel);
    }

    @Test
    void isNotSureWhenTheHotelHasNoKeys() {
        assertNotSure(UUID.randomUUID());
    }

    @Test
    void isNotSureWhenTheSavedKeysCannotBeRead() {
        main.update("UPDATE provider_payment_account SET client_secret_encrypted = ? WHERE provider_id = ?",
                new byte[48], hotel);
        assertNotSure(hotel);
    }

    @Test
    void savedKeysAreEncryptedAndDifferentEachTime() {
        byte[] first = cipher.encrypt("hotel-secret");
        assertThat(new String(first, StandardCharsets.ISO_8859_1)).doesNotContain("hotel-secret");
        assertThat(cipher.encrypt("hotel-secret")).isNotEqualTo(first);
        assertThat(cipher.decrypt(first)).isEqualTo("hotel-secret");
    }

    @Test
    void startsWithoutASecretButRefusesToUseKeys() {
        assertThatThrownBy(() -> new PayPalKeyCipher("").encrypt("key")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new PayPalKeyCipher("too-short")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("too-short");
    }

    private void assertNotSure(UUID provider) {
        assertThatThrownBy(() -> payments.verify(provider, "CAP-1", "ORDER-1"))
                .isInstanceOf(PaymentUnavailableException.class);
    }

    private void saveKeys(String id, String secret) {
        main.update("""
                INSERT INTO provider_payment_account(provider_id, merchant_id, verified_at,
                    client_id_encrypted, client_secret_encrypted) VALUES (?, ?, now(), ?, ?)
                ON CONFLICT (provider_id) DO UPDATE SET client_secret_encrypted = EXCLUDED.client_secret_encrypted
                """, hotel, merchant, cipher.encrypt(id), cipher.encrypt(secret));
    }

    private static String order(String merchant, String status, String amount, String currency) {
        return """
                {"id": "ORDER-1", "payer": {"payer_id": "BUYER-1"}, "purchase_units": [{
                  "payee": {"merchant_id": "%s"},
                  "payments": {"captures": [{"id": "CAP-1", "status": "%s", "custom_id": "US-quote",
                    "amount": {"value": "%s", "currency_code": "%s"}}]}}]}
                """.formatted(merchant, status, amount, currency);
    }

    private static HttpServer startPayPal() {
        try {
            var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            String keys = "Basic " + Base64.getEncoder().encodeToString("hotel-id:hotel-secret".getBytes());
            server.createContext("/", exchange -> {
                calls++;
                boolean login = exchange.getRequestURI().getPath().equals("/v1/oauth2/token");
                String sent = exchange.getRequestHeaders().getFirst("Authorization");
                int status = !(login ? keys : "Bearer token-1").equals(sent) ? 401 : login ? 200 : orderStatus;
                byte[] body = (status != 200 ? "{}" : login ? "{\"access_token\": \"token-1\"}" : order).getBytes();
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
