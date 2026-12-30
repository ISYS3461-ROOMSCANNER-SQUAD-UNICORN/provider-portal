package com.roomscanner.provider.auth.internal.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.roomscanner.provider.auth.internal.service.ActivationLinkException;
import com.roomscanner.provider.auth.internal.service.InvalidFieldException;
import com.roomscanner.provider.auth.internal.service.LoginException;

@RestControllerAdvice(basePackageClasses = AccountController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class AuthExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<AuthError> invalidRequest(MethodArgumentNotValidException exception) {
        List<AuthErrorDetail> details = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new AuthErrorDetail(error.getField(), error.getDefaultMessage()))
                .distinct().toList();
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "One or more fields need attention.", details);
    }

    @ExceptionHandler(InvalidFieldException.class)
    ResponseEntity<AuthError> invalidField(InvalidFieldException exception) {
        return error(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", exception.getMessage(),
                List.of(new AuthErrorDetail(exception.getField(), exception.getMessage())));
    }

    @ExceptionHandler(LoginException.class)
    ResponseEntity<AuthError> loginFailed(LoginException exception) {
        String code = exception.locked() ? "ACCOUNT_LOCKED"
                : exception.getMessage().equals("Activate your account first.")
                        ? "ACTIVATION_REQUIRED" : "AUTHENTICATION_FAILED";
        return error(HttpStatus.UNAUTHORIZED, code, exception.getMessage(),
                List.of(new AuthErrorDetail("password", exception.getMessage())));
    }

    @ExceptionHandler(ActivationLinkException.class)
    ResponseEntity<AuthError> invalidActivationLink(ActivationLinkException exception) {
        return error(HttpStatus.GONE, "ACTIVATION_LINK_EXPIRED", exception.getMessage(),
                List.of(new AuthErrorDetail("token", exception.getMessage())));
    }

    @ExceptionHandler(MailException.class)
    ResponseEntity<AuthError> mailUnavailable(MailException exception) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_UNAVAILABLE",
                "We couldn't send the activation email. Please try again.",
                List.of(new AuthErrorDetail("email", "The activation email could not be sent.")));
    }

    @ExceptionHandler(RedisConnectionFailureException.class)
    ResponseEntity<AuthError> loginStoreUnavailable(RedisConnectionFailureException exception) {
        return error(HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE",
                "Log in is temporarily unavailable. Please try again.",
                List.of(new AuthErrorDetail("password", "Log in is temporarily unavailable.")));
    }

    private ResponseEntity<AuthError> error(HttpStatus status, String code, String message,
            List<AuthErrorDetail> details) {
        return ResponseEntity.status(status)
                .body(new AuthError(code, message, UUID.randomUUID().toString(), details));
    }
}
