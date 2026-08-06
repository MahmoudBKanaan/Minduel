package com.minduel.safety.api;

import com.minduel.safety.application.AuthenticationFailureException;
import com.minduel.safety.application.ObjectForbiddenException;
import com.minduel.safety.application.ReportRateLimitService;
import com.minduel.safety.application.ReportRateLimitedException;
import com.minduel.safety.application.StateConflictException;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {ReportController.class, AppealController.class})
public final class SafetyApiExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, Object>> bad() {
        return p(400, "INVALID_REQUEST", "Request rejected");
    }

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<Map<String, Object>> badTransport() {
        return p(400, "INVALID_REQUEST", "Request rejected");
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<Map<String, Object>> auth() {
        return p(401, "AUTHENTICATION_FAILED", "Request rejected");
    }

    @ExceptionHandler(ObjectForbiddenException.class)
    ResponseEntity<Map<String, Object>> forbidden() {
        return p(403, "OBJECT_FORBIDDEN", "Request rejected");
    }

    @ExceptionHandler(StateConflictException.class)
    ResponseEntity<Map<String, Object>> conflict() {
        return p(409, "STATE_CONFLICT", "Request rejected");
    }

    /** Never include exact rate thresholds in problem detail (KB FR-054 / VAL-008). */
    @ExceptionHandler(ReportRateLimitedException.class)
    public ResponseEntity<Map<String, Object>> rateLimited() {
        return p(429, ReportRateLimitService.SAFE_ERROR_CODE, ReportRateLimitService.SAFE_USER_FACING_MESSAGE);
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<Map<String, Object>> internal() {
        return p(500, "INTERNAL_ERROR", "An internal error occurred");
    }

    private static ResponseEntity<Map<String, Object>> p(int status, String code, String detail) {
        String correlation = UUID.randomUUID().toString();
        return ResponseEntity.status(status)
                .header("X-Correlation-Id", correlation)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(Map.of("status", status, "code", code, "detail", detail, "correlationId", correlation));
    }
}
