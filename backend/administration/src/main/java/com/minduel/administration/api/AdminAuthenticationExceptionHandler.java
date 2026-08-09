package com.minduel.administration.api;

import com.minduel.administration.security.AdminAuthenticationException;
import com.minduel.administration.security.AdminAuthorizationException;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = "com.minduel.administration.api")
public class AdminAuthenticationExceptionHandler {
    @ExceptionHandler(AdminAuthenticationException.class)
    ResponseEntity<Map<String, Object>> authenticationFailure() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                        "type", "about:blank",
                        "title", "Administrator authentication failed",
                        "status", 401,
                        "code", "ADMIN_AUTHENTICATION_FAILED",
                        "correlationId", "unavailable"));
    }

    @ExceptionHandler(AdminAuthorizationException.class)
    ResponseEntity<Map<String, Object>> authorizationFailure(AdminAuthorizationException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of(
                        "type", "about:blank",
                        "title", "Administrator permission denied",
                        "status", 403,
                        "code", "ADMIN_PERMISSION_DENIED",
                        "detail", exception.getMessage(),
                        "correlationId", "unavailable"));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, Object>> invalidRequest(IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, "ADMIN_REQUEST_INVALID", exception.getMessage());
    }

    @ExceptionHandler({IllegalStateException.class, DataIntegrityViolationException.class})
    ResponseEntity<Map<String, Object>> conflict(RuntimeException exception) {
        String detail = exception instanceof DataIntegrityViolationException
                ? "The operation conflicts with authoritative state"
                : exception.getMessage();
        return problem(HttpStatus.CONFLICT, "ADMIN_STATE_CONFLICT", detail);
    }

    private static ResponseEntity<Map<String, Object>> problem(HttpStatus status, String code, String detail) {
        return ResponseEntity.status(status)
                .body(Map.of(
                        "type",
                        "about:blank",
                        "title",
                        status.getReasonPhrase(),
                        "status",
                        status.value(),
                        "code",
                        code,
                        "detail",
                        detail == null ? status.getReasonPhrase() : detail,
                        "correlationId",
                        "unavailable"));
    }
}
