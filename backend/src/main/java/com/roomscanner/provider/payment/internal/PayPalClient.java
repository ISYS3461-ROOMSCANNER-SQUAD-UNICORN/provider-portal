package com.roomscanner.provider.payment.internal;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Logs in to PayPal with a hotel's own saved keys. */
@Component
class PayPalClient {
    private final JdbcTemplate main;
    private final PayPalKeyCipher cipher;
    private final RestClient http;

    PayPalClient(@Qualifier("mainJdbcTemplate") JdbcTemplate main, PayPalKeyCipher cipher,
            RestClient.Builder builder, @Value("${app.payment.paypal-url}") String url) {
        this.main = main;
        this.cipher = cipher;
        var requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        requests.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.baseUrl(url).requestFactory(requests).build();
    }

    RestClient http() { return http; }

    Account account(UUID providerId) {
        return main.query("""
                SELECT merchant_id, client_id_encrypted, client_secret_encrypted
                FROM provider_payment_account WHERE provider_id = ?
                """, (row, n) -> new Account(row.getString(1), cipher.decrypt(row.getBytes(2)),
                cipher.decrypt(row.getBytes(3))), providerId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("This provider has no PayPal account"));
    }

    String token(Account hotel) {
        // ponytail: a new PayPal token per call; keep it until it expires if calls become frequent.
        return required(http.post().uri("/v1/oauth2/token")
                .headers(headers -> headers.setBasicAuth(hotel.clientId(), hotel.secret()))
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body("grant_type=client_credentials")
                .retrieve().body(JsonNode.class)).path("access_token").asText();
    }

    static JsonNode required(JsonNode reply) {
        if (reply == null) throw new RestClientException("PayPal sent an empty reply");
        return reply;
    }

    record Account(String merchantId, String clientId, String secret) {}
}
