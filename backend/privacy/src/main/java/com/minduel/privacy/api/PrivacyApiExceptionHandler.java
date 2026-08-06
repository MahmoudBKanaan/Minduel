package com.minduel.privacy.api;

import com.minduel.privacy.application.AuthenticationFailureException;
import com.minduel.privacy.application.ObjectForbiddenException;
import com.minduel.privacy.application.StateConflictException;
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

@RestControllerAdvice(assignableTypes = PrivacyController.class)
public final class PrivacyApiExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, Object>> bad() {
        return p(400, "INVALID_REQUEST");
    }

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class,
        MethodArgumentTypeMismatchException.class
    })
    ResponseEntity<Map<String, Object>> badTransport() {
        return p(400, "INVALID_REQUEST");
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<Map<String, Object>> auth() {
        return p(401, "AUTHENTICATION_FAILED");
    }

    @ExceptionHandler(ObjectForbiddenException.class)
    ResponseEntity<Map<String, Object>> forbidden() {
        return p(403, "OBJECT_FORBIDDEN");
    }

    @ExceptionHandler(StateConflictException.class)
    ResponseEntity<Map<String, Object>> conflict() {
        return p(409, "STATE_CONFLICT");
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<Map<String, Object>> internal() {
        return p(500, "INTERNAL_ERROR");
    }

    private static ResponseEntity<Map<String, Object>> p(int s, String code) {
        String c = UUID.randomUUID().toString();
        return ResponseEntity.status(s)
                .header("X-Correlation-Id", c)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(Map.of(
                        "status",
                        s,
                        "code",
                        code,
                        "detail",
                        s == 500 ? "An internal error occurred" : "Request rejected",
                        "correlationId",
                        c));
    }
}
