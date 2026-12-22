package com.roomscanner.provider.platform;

import java.util.List;

/** The contract's error reply (§3.5). */
public record ApiError(String code, String message, String correlationId, List<FieldProblem> details) {
    public record FieldProblem(String field, String message) {}
}