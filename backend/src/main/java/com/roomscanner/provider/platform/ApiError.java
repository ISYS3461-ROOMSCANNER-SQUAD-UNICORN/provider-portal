package com.roomscanner.provider.platform;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonInclude;

/** The contract's error reply (§3.5). details is left out unless the code is VALIDATION_FAILED. */
public record ApiError(String code, String message, String correlationId,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<FieldProblem> details) {
    public record FieldProblem(String field, String message) {}
}
