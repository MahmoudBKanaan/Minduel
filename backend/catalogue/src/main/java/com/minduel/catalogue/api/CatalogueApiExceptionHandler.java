package com.minduel.catalogue.api;

import com.minduel.catalogue.application.AuthenticationFailureException;
import com.minduel.catalogue.application.ObjectForbiddenException;
import com.minduel.catalogue.application.StateConflictException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = CompetitionController.class)
public final class CatalogueApiExceptionHandler {
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, IllegalArgumentException.class})
    ResponseEntity<Map<String, Object>> bad(HttpServletRequest r) {
        return p(400, "INVALID_REQUEST", r);
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<Map<String, Object>> auth(HttpServletRequest r) {
        return p(401, "AUTHENTICATION_FAILED", r);
    }

    @ExceptionHandler(ObjectForbiddenException.class)
    ResponseEntity<Map<String, Object>> forbidden(HttpServletRequest r) {
        return p(403, "OBJECT_FORBIDDEN", r);
    }

    @ExceptionHandler(StateConflictException.class)
    ResponseEntity<Map<String, Object>> conflict(HttpServletRequest r) {
        return p(409, "STATE_CONFLICT", r);
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<Map<String, Object>> internal(HttpServletRequest r) {
        return p(500, "INTERNAL_ERROR", r);
    }

    private static ResponseEntity<Map<String, Object>> p(int status, String code, HttpServletRequest r) {
        String c;
        try {
            c = UUID.fromString(r.getHeader("X-Correlation-Id")).toString();
        } catch (Exception e) {
            c = UUID.randomUUID().toString();
        }
        return ResponseEntity.status(status)
                .header("X-Correlation-Id", c)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(Map.of(
                        "status",
                        status,
                        "code",
                        code,
                        "detail",
                        status == 500 ? "An internal error occurred" : "Request rejected",
                        "correlationId",
                        c,
                        "retryable",
                        status == 500));
    }
}
