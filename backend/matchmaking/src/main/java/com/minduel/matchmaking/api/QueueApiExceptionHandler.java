package com.minduel.matchmaking.api;

import com.minduel.matchmaking.application.AuthenticationFailureException;
import com.minduel.matchmaking.application.ObjectForbiddenException;
import com.minduel.matchmaking.application.QueueDeniedException;
import com.minduel.matchmaking.application.StateConflictException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = {QueueController.class, MatchController.class})
public final class QueueApiExceptionHandler {
    @ExceptionHandler({
        IllegalArgumentException.class,
        MethodArgumentNotValidException.class,
        HttpMessageNotReadableException.class
    })
    ResponseEntity<Map<String, Object>> bad(HttpServletRequest request) {
        return problem(400, "INVALID_REQUEST");
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<Map<String, Object>> auth(HttpServletRequest request) {
        return problem(401, "AUTHENTICATION_FAILED");
    }

    @ExceptionHandler(ObjectForbiddenException.class)
    ResponseEntity<Map<String, Object>> forbidden(HttpServletRequest request) {
        return problem(403, "OBJECT_FORBIDDEN");
    }

    @ExceptionHandler(QueueDeniedException.class)
    ResponseEntity<Map<String, Object>> denied(QueueDeniedException ex) {
        return problem(403, ex.publicReasonCode());
    }

    @ExceptionHandler(StateConflictException.class)
    ResponseEntity<Map<String, Object>> conflict(HttpServletRequest request) {
        return problem(409, "STATE_CONFLICT");
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<Map<String, Object>> internal(HttpServletRequest request) {
        return problem(500, "INTERNAL_ERROR");
    }

    private static ResponseEntity<Map<String, Object>> problem(int status, String code) {
        String correlationId = UUID.randomUUID().toString();
        return ResponseEntity.status(status)
                .header("X-Correlation-Id", correlationId)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(Map.of(
                        "status",
                        status,
                        "code",
                        code,
                        "detail",
                        status == 500 ? "An internal error occurred" : "Request rejected",
                        "correlationId",
                        correlationId));
    }
}
