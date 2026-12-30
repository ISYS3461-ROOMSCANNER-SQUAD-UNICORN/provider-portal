package com.roomscanner.provider.payment.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roomscanner.provider.payment.PaymentUnavailableException;
import com.roomscanner.provider.payment.PayoutRefusedException;
import com.roomscanner.provider.payment.PayoutSender.Payout;
import com.roomscanner.provider.payment.PayoutSender.Result;
import com.roomscanner.provider.payment.PayoutSender.Status;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The stand-in's replies are copied from PayPal's sandbox (31 Dec 2026). */
class PayPalPayoutSenderTests {
    private static final UUID HOTEL = UUID.randomUUID();
    private static final Payout REFUND = new Payout("US-refund", "BUYER-1", 21605, "USD");

    private HttpServer server;
    private PayPalPayoutSender sender;
    private int status = 200;
    private String reply = "{}";
    private String sentBody;
    private String sentRequestId;

    @BeforeEach
    void startPayPal() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            boolean login = exchange.getRequestURI().getPath().equals("/v1/oauth2/token");
            if (!login) {
                sentRequestId = exchange.getRequestHeaders().getFirst("PayPal-Request-Id");
                sentBody = new String(exchange.getRequestBody().readAllBytes());
            }
            byte[] body = (login ? "{\"access_token\": \"token-1\"}" : reply).getBytes();
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(login ? 200 : status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        sender = new PayPalPayoutSender(new PayPalClient(null, null, RestClient.builder(), url) {
            @Override
            Account account(UUID providerId) {
                if (!HOTEL.equals(providerId)) throw new IllegalStateException("This provider has no PayPal account");
                return new Account("M-1", "hotel-id", "hotel-secret");
            }
        });
    }

    @AfterEach
    void stopPayPal() { server.stop(0); }

    @Test
    void sendsTheRefundUnderOurOwnPayoutId() throws IOException {
        status = 201;
        reply = "{\"batch_header\": {\"payout_batch_id\": \"BATCH-1\", \"batch_status\": \"PENDING\"}}";

        assertThat(sender.send(HOTEL, REFUND)).contains("BATCH-1");

        assertThat(sentRequestId).isEqualTo("US-refund");
        JsonNode sent = new ObjectMapper().readTree(sentBody);
        assertThat(sent.at("/sender_batch_header/sender_batch_id").asText()).isEqualTo("US-refund");
        assertThat(sent.at("/items/0/recipient_type").asText()).isEqualTo("PAYPAL_ID");
        assertThat(sent.at("/items/0/receiver").asText()).isEqualTo("BUYER-1");
        assertThat(sent.at("/items/0/amount/value").asText()).isEqualTo("216.05");
        assertThat(sent.at("/items/0/amount/currency").asText()).isEqualTo("USD");
    }

    @Test
    void aRepeatFindsTheBatchPayPalAlreadyHas() {
        status = 400;
        reply = alreadySent("[{\"href\": \"https://api.sandbox.paypal.com/v1/payments/payouts/BATCH-1\"}]");
        assertThat(sender.send(HOTEL, REFUND)).contains("BATCH-1");
    }

    @Test
    void aRepeatWithoutALinkIsNeverTreatedAsARefusal() {
        status = 400;
        reply = alreadySent("[]");
        assertThat(sender.send(HOTEL, REFUND)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 422})
    void aClearRefusalGivesPayPalsReason(int code) {
        status = code;
        reply = "{\"name\": \"INSUFFICIENT_FUNDS\", \"message\": \"Sender does not have enough funds.\", \"details\": []}";
        assertThatThrownBy(() -> sender.send(HOTEL, REFUND)).isInstanceOf(PayoutRefusedException.class)
                .hasMessage("Sender does not have enough funds.");
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 404, 429, 500, 503})
    void isNotSureWhenPayPalHasAProblem(int code) {
        status = code;
        assertThatThrownBy(() -> sender.send(HOTEL, REFUND)).isInstanceOf(PaymentUnavailableException.class);
        assertThatThrownBy(() -> sender.check(HOTEL, "BATCH-1")).isInstanceOf(PaymentUnavailableException.class);
    }

    @Test
    void isNotSureWhenTheReplyHasNoBatchOrTheHotelHasNoKeys() {
        assertThatThrownBy(() -> sender.send(HOTEL, REFUND)).isInstanceOf(PaymentUnavailableException.class);
        assertThatThrownBy(() -> sender.send(UUID.randomUUID(), REFUND)).isInstanceOf(PaymentUnavailableException.class);
    }

    @ParameterizedTest
    @CsvSource({"PROCESSING, SUCCESS, SUCCEEDED", "PENDING, PENDING, PENDING", "SUCCESS, UNCLAIMED, PENDING",
            "SUCCESS, ONHOLD, PENDING", "SUCCESS, RETURNED, FAILED", "SUCCESS, BLOCKED, FAILED", "DENIED, PENDING, FAILED"})
    void readsTheResult(String batch, String item, Status expected) {
        reply = "{\"batch_header\": {\"batch_status\": \"%s\"}, \"items\": [{\"transaction_status\": \"%s\"}]}"
                .formatted(batch, item);
        assertThat(sender.check(HOTEL, "BATCH-1").status()).isEqualTo(expected);
    }

    @Test
    void aFailedPayoutKeepsPayPalsReason() {
        reply = """
                {"batch_header": {"batch_status": "SUCCESS"}, "items": [{"transaction_status": "FAILED",
                  "errors": {"name": "RECEIVER_ACCOUNT_INVALID", "message": "Receiver's account is invalid."}}]}
                """;
        assertThat(sender.check(HOTEL, "BATCH-1")).isEqualTo(new Result(Status.FAILED, "Receiver's account is invalid."));
    }

    @Test
    void aBatchWithNoItemsYetIsPending() {
        reply = "{\"batch_header\": {\"batch_status\": \"PENDING\"}}";
        assertThat(sender.check(HOTEL, "BATCH-1")).isEqualTo(new Result(Status.PENDING, null));
    }

    private static String alreadySent(String links) {
        return """
                {"name": "USER_BUSINESS_ERROR", "message": "User business error.", "details": [{"field": "SENDER_BATCH_ID",
                  "issue": "Batch with given sender_batch_id already exists", "link": %s}]}
                """.formatted(links);
    }
}
