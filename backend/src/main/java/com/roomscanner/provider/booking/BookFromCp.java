package com.roomscanner.provider.booking;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.TreeMap;

public interface BookFromCp {
    Reply create(Request request);

    class Request {
        @NotBlank @Size(max = 255) public String requestId;
        @NotBlank @Pattern(regexp = "(US|CA)-[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}")
        public String quoteId;
        @NotBlank @Size(max = 255) public String paymentReference;
        @NotBlank @Size(max = 255) public String payerOrderId;
        @NotBlank @Email @Size(max = 254) public String customerEmail;
        @NotBlank @Pattern(regexp = "\\+[1-9][0-9]{1,14}") public String customerPhone;
        @NotBlank @Size(max = 100) public String customerCountryOfResidence;

        private final Map<String, JsonNode> details = new TreeMap<>();

        @JsonAnySetter
        public void add(String name, JsonNode value) {
            details.put(name, value);
        }

        @com.fasterxml.jackson.annotation.JsonAnyGetter
        public Map<String, JsonNode> details() {
            return details;
        }
    }

    record Reply(int status, ObjectNode body) {
        public static Reply error(int status, String code, String id) {
            return new Reply(status, com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode()
                    .put("code", code).put("message", code.replace('_', ' ')).put("correlationId", id));
        }
    }
}
