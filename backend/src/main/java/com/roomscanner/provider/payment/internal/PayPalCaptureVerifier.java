package com.roomscanner.provider.payment.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.roomscanner.provider.payment.CaptureVerifier;
import com.roomscanner.provider.payment.PaymentUnavailableException;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** C5.2: asks PayPal, with the hotel's own keys, whether the customer really paid this hotel. */
@Service
class PayPalCaptureVerifier implements CaptureVerifier {
    private static final Logger log = LoggerFactory.getLogger(PayPalCaptureVerifier.class);
    /** PayPal's answers for an order that does not exist or is not this hotel's. */
    private static final Set<Integer> NOT_THIS_HOTELS_ORDER = Set.of(400, 403, 404, 422);

    private final JdbcTemplate main;
    private final PayPalKeyCipher cipher;
    private final RestClient paypal;

    PayPalCaptureVerifier(@Qualifier("mainJdbcTemplate") JdbcTemplate main, PayPalKeyCipher cipher,
            RestClient.Builder builder, @Value("${app.payment.paypal-url}") String url) {
        this.main = main;
        this.cipher = cipher;
        var requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        requests.setReadTimeout(Duration.ofSeconds(10));
        this.paypal = builder.baseUrl(url).requestFactory(requests).build();
    }

    @Override
    public Optional<Capture> verify(UUID providerId, String paymentReference, String payerOrderId) {
        // CP sends this value and we put it in PayPal's address, so only PayPal's own ID format gets through.
        if (!payerOrderId.matches("[A-Za-z0-9-]{1,64}")) return Optional.empty();
        try {
            Account hotel = account(providerId);
            return order(hotel, payerOrderId).flatMap(order -> capture(order, hotel.merchantId(), paymentReference));
        } catch (RestClientException | IllegalStateException | ArithmeticException | NumberFormatException failure) {
            log.warn("Could not check a payment for provider {}: {}", providerId, failure.getMessage());
            throw new PaymentUnavailableException("PayPal could not confirm the payment right now", failure);
        }
    }

    private Account account(UUID providerId) {
        return main.query("""
                SELECT merchant_id, client_id_encrypted, client_secret_encrypted
                FROM provider_payment_account WHERE provider_id = ?
                """, (row, n) -> new Account(row.getString(1), cipher.decrypt(row.getBytes(2)),
                cipher.decrypt(row.getBytes(3))), providerId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("This provider has no PayPal account"));
    }

    private Optional<JsonNode> order(Account hotel, String orderId) {
        // ponytail: a new PayPal token per booking; keep it until it expires if bookings become frequent.
        String token = required(paypal.post().uri("/v1/oauth2/token")
                .headers(headers -> headers.setBasicAuth(hotel.clientId(), hotel.secret()))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body("grant_type=client_credentials")
                .retrieve().body(JsonNode.class)).path("access_token").asText();
        try {
            return Optional.of(required(paypal.get().uri("/v2/checkout/orders/{id}", orderId)
                    .headers(headers -> headers.setBearerAuth(token)).retrieve().body(JsonNode.class)));
        } catch (HttpClientErrorException refused) {
            if (NOT_THIS_HOTELS_ORDER.contains(refused.getStatusCode().value())) return Optional.empty();
            throw refused;
        }
    }

    /** The order lists its own payments, so finding the payment here also proves the two belong together. */
    private static Optional<Capture> capture(JsonNode order, String merchantId, String paymentReference) {
        String payer = order.path("payer").path("payer_id").asText();
        for (JsonNode unit : order.path("purchase_units")) {
            if (!merchantId.equals(unit.path("payee").path("merchant_id").asText())) continue;
            for (JsonNode paid : unit.path("payments").path("captures")) {
                if (!paymentReference.equals(paid.path("id").asText())) continue;
                if (!"COMPLETED".equals(paid.path("status").asText()) || payer.isBlank()) return Optional.empty();
                JsonNode amount = paid.path("amount");
                return Optional.of(new Capture(paid.path("custom_id").asText(), payer,
                        new BigDecimal(amount.path("value").asText()).movePointRight(2).intValueExact(),
                        amount.path("currency_code").asText()));
            }
        }
        return Optional.empty();
    }

    private static JsonNode required(JsonNode reply) {
        if (reply == null) throw new RestClientException("PayPal sent an empty reply");
        return reply;
    }

    private record Account(String merchantId, String clientId, String secret) {}
}
