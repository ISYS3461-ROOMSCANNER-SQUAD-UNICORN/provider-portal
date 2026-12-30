package com.roomscanner.provider.payment.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.roomscanner.provider.payment.PaymentUnavailableException;
import com.roomscanner.provider.payment.PayoutRefusedException;
import com.roomscanner.provider.payment.PayoutSender;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/** Sends one payout per PayPal batch, so our payout ID is also the batch's ID. */
@Service
class PayPalPayoutSender implements PayoutSender {
    /** PayPal understood the payout and said no. Any other error leaves us unsure, so we try again. */
    private static final Set<Integer> REFUSED = Set.of(400, 422);
    /** The money did not reach the customer, or went back to the hotel. */
    private static final Set<String> NOT_PAID =
            Set.of("FAILED", "RETURNED", "BLOCKED", "REFUNDED", "REVERSED", "DENIED", "CANCELED");

    private final PayPalClient paypal;

    PayPalPayoutSender(PayPalClient paypal) {
        this.paypal = paypal;
    }

    @Override
    public Optional<String> send(UUID providerId, Payout payout) {
        try {
            String token = paypal.token(paypal.account(providerId));
            try {
                String batchId = PayPalClient.required(paypal.http().post().uri("/v1/payments/payouts")
                        .headers(headers -> {
                            headers.setBearerAuth(token);
                            headers.set("PayPal-Request-Id", payout.id());
                        })
                        .contentType(MediaType.APPLICATION_JSON).body(batch(payout))
                        .retrieve().body(JsonNode.class)).path("batch_header").path("payout_batch_id").asText();
                if (batchId.isBlank()) throw new RestClientException("PayPal sent no batch ID");
                return Optional.of(batchId);
            } catch (HttpClientErrorException refused) {
                if (!REFUSED.contains(refused.getStatusCode().value())) throw refused;
                return originalBatch(refused);
            }
        } catch (RestClientException | IllegalStateException failure) {
            throw new PaymentUnavailableException("PayPal could not take the payout right now", failure);
        }
    }

    @Override
    public Result check(UUID providerId, String batchId) {
        try {
            JsonNode batch = PayPalClient.required(paypal.http().get().uri("/v1/payments/payouts/{id}", batchId)
                    .headers(headers -> headers.setBearerAuth(paypal.token(paypal.account(providerId))))
                    .retrieve().body(JsonNode.class));
            JsonNode item = batch.path("items").path(0);
            String itemStatus = item.path("transaction_status").asText();
            String batchStatus = batch.path("batch_header").path("batch_status").asText();
            if ("SUCCESS".equals(itemStatus)) return new Result(Status.SUCCEEDED, null);
            if (NOT_PAID.contains(itemStatus)) return new Result(Status.FAILED, reason(item.path("errors"), itemStatus));
            if (NOT_PAID.contains(batchStatus)) return new Result(Status.FAILED, reason(item.path("errors"), batchStatus));
            return new Result(Status.PENDING, null); // also UNCLAIMED and ONHOLD: PayPal has not finished
        } catch (RestClientException | IllegalStateException failure) {
            throw new PaymentUnavailableException("PayPal could not check the payout right now", failure);
        }
    }

    private static Map<String, Object> batch(Payout payout) {
        return Map.of(
                "sender_batch_header", Map.of("sender_batch_id", payout.id(), "email_subject", "Your booking refund"),
                "items", List.of(Map.of(
                        "recipient_type", "PAYPAL_ID", "receiver", payout.payerAccountId(), "sender_item_id", payout.id(),
                        "amount", Map.of("value", BigDecimal.valueOf(payout.cents(), 2).toPlainString(),
                                "currency", payout.currency()))));
    }

    /**
     * A repeat is refused with a link to the batch PayPal already has. PayPal checks this before the balance
     * and the receiver (sandbox, 31 Dec 2026), so any other refusal means this payout was never paid.
     */
    private static Optional<String> originalBatch(HttpClientErrorException refused) {
        JsonNode error = refused.getResponseBodyAs(JsonNode.class);
        if (error == null) error = JsonNodeFactory.instance.objectNode();
        for (JsonNode detail : error.path("details")) {
            if (!"SENDER_BATCH_ID".equalsIgnoreCase(detail.path("field").asText())) continue;
            String link = detail.path("link").path(0).path("href").asText();
            return Optional.of(link.substring(link.lastIndexOf('/') + 1)).filter(id -> !id.isBlank());
        }
        JsonNode detail = error.path("details").path(0).path("issue");
        throw new PayoutRefusedException(detail.isTextual() ? detail.asText()
                : reason(error, "HTTP " + refused.getStatusCode().value()));
    }

    private static String reason(JsonNode error, String otherwise) {
        return error.path("message").asText(error.path("name").asText(otherwise));
    }
}
