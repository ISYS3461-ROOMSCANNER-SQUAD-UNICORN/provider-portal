package com.roomscanner.provider.auth.internal.controller;

import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.roomscanner.provider.auth.internal.service.ActivationLinkException;
import com.roomscanner.provider.auth.internal.service.LoginException;
import com.roomscanner.provider.platform.ApiError;
import com.roomscanner.provider.platform.ApiError.FieldProblem;
import com.roomscanner.provider.platform.InvalidFieldException;

@RestControllerAdvice(basePackageClasses = AccountController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class AuthExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(AuthExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalidRequest(MethodArgumentNotValidException exception) {
        List<FieldProblem> details = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
                .distinct().toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "One or more fields need attention.", details);
    }

    @ExceptionHandler(InvalidFieldException.class)
    ResponseEntity<ApiError> invalidField(InvalidFieldException exception) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", exception.getMessage(),
                List.of(new FieldProblem(exception.field(), exception.getMessage())));
    }

    @ExceptionHandler(LoginException.class)
    ResponseEntity<ApiError> loginFailed(LoginException exception) {
        return error(HttpStatus.UNAUTHORIZED, exception.code(), exception.getMessage(),
                List.of(new FieldProblem("password", exception.getMessage())));
    }

    @ExceptionHandler(ActivationLinkException.class)
    ResponseEntity<ApiError> invalidActivationLink(ActivationLinkException exception) {
        return error(HttpStatus.GONE, "ACTIVATION_LINK_EXPIRED", exception.getMessage(),
                List.of(new FieldProblem("token", exception.getMessage())));
    }

    @ExceptionHandler(MailException.class)
    ResponseEntity<ApiError> mailUnavailable(MailException exception) {
        var reply = error(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_UNAVAILABLE",
                "We couldn't send the activation email. Please try again.",
                List.of(new FieldProblem("email", "The activation email could not be sent.")));
        // Only the kind of error: the message can hold the user's address.
        log.warn("Activation email failed {}: {}", reply.getBody().correlationId(), exception.getClass().getSimpleName());
        return reply;
    }

    @ExceptionHandler({RedisConnectionFailureException.class, RedisSystemException.class, QueryTimeoutException.class})
    ResponseEntity<ApiError> loginStoreUnavailable(RuntimeException exception) {
        var reply = error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE",
                "Log in is temporarily unavailable. Please try again.",
                List.of(new FieldProblem("password", "Log in is temporarily unavailable.")));
        log.warn("Login Redis failed {}: {}", reply.getBody().correlationId(), exception.toString());
        return reply;
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String code, String message,
            List<FieldProblem> details) {
        return ResponseEntity.status(status)
                .body(new ApiError(code, message, UUID.randomUUID().toString(), details));
    }
}
