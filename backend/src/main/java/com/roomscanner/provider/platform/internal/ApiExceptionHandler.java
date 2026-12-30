package com.roomscanner.provider.platform.internal;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.roomscanner.provider.platform.ApiError;
import com.roomscanner.provider.platform.ApiError.FieldProblem;
import com.roomscanner.provider.platform.InvalidFieldException;
import com.roomscanner.provider.platform.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** One place that turns bad input into the contract's error reply (§3.5). */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE) // before Spring's own problem-details handler
class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    private static final String WRONG_FORMAT = "is missing or has the wrong format";

    /** A rule such as @NotBlank failed. */
    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError handle(MethodArgumentNotValidException error) {
        return validationFailed(error.getBindingResult().getFieldErrors().stream()
                .map(field -> new FieldProblem(field.getField(), field.isBindingFailure()
                        ? WRONG_FORMAT : field.getDefaultMessage())).toList());
    }

    /** A service found a field that breaks a rule. */
    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError handle(InvalidFieldException error) {
        return validationFailed(List.of(new FieldProblem(error.field(), error.getMessage())));
    }

    /** The JSON is broken, or a value has the wrong type, such as a date that is not a date. */
    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError handle(HttpMessageNotReadableException error) {
        String field = "body";
        if (error.getCause() instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
            field = mapping.getPath().stream().map(JsonMappingException.Reference::getFieldName)
                    .filter(name -> name != null).collect(Collectors.joining("."));
        }
        return validationFailed(List.of(new FieldProblem(field, WRONG_FORMAT)));
    }

    /** TODO #177 (CP integration): the contract asks for a 404 but lists no code for it. Confirm NOT_FOUND with CP. */
    @ExceptionHandler
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ApiError handle(NotFoundException error) {
        String correlationId = "req-" + UUID.randomUUID();
        log.info("Not found {}: {}", correlationId, error.getMessage());
        return new ApiError(HttpStatus.NOT_FOUND.name(), error.getMessage(), correlationId, null);
    }

    private ApiError validationFailed(List<FieldProblem> details) {
        String correlationId = "req-" + UUID.randomUUID();
        log.info("Rejected request {}: {}", correlationId, details);
        return new ApiError("VALIDATION_FAILED", "Request validation failed", correlationId, details);
    }
}