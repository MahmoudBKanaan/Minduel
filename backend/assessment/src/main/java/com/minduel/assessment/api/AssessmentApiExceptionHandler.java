package com.minduel.assessment.api;

import com.minduel.assessment.application.AuthenticationFailureException;
import com.minduel.assessment.application.ObjectForbiddenException;
import com.minduel.assessment.application.StateConflictException;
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
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {AssessmentController.class, AffinityController.class})
public final class AssessmentApiExceptionHandler {
    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        MethodArgumentTypeMismatchException.class,
        HandlerMethodValidationException.class,
        HttpMessageNotReadableException.class,
        IllegalArgumentException.class
    })
    ResponseEntity<Map<String, Object>> validation(HttpServletRequest request) {
        return problem(400, "INVALID_REQUEST", "Request validation failed", request);
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<Map<String, Object>> unauthenticated(HttpServletRequest request) {
        return problem(401, "AUTHENTICATION_FAILED", "Authentication failed", request);
    }

    @ExceptionHandler(ObjectForbiddenException.class)
    ResponseEntity<Map<String, Object>> forbidden(HttpServletRequest request) {
        return problem(403, "OBJECT_FORBIDDEN", "Operation forbidden", request);
    }

    @ExceptionHandler(StateConflictException.class)
    ResponseEntity<Map<String, Object>> conflict(HttpServletRequest request) {
        return problem(409, "STATE_CONFLICT", "Assessment state conflict", request);
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<Map<String, Object>> internal(HttpServletRequest request) {
        return problem(500, "INTERNAL_ERROR", "An internal error occurred", request);
    }

    private static ResponseEntity<Map<String, Object>> problem(
            int status, String code, String detail, HttpServletRequest request) {
        String correlationId;
        try {
            String candidate = request.getHeader("X-Correlation-Id");
            correlationId = candidate == null
                    ? UUID.randomUUID().toString()
                    : UUID.fromString(candidate).toString();
        } catch (IllegalArgumentException ignored) {
            correlationId = UUID.randomUUID().toString();
        }
        Map<String, Object> body = Map.of(
                "type", "https://problems.minduel.invalid/" + code.toLowerCase(java.util.Locale.ROOT),
                "title", code.replace('_', ' '),
                "status", status,
                "code", code,
                "detail", detail,
                "correlationId", correlationId,
                "retryable", status >= 500);
        return ResponseEntity.status(status)
                .header("X-Correlation-Id", correlationId)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(body);
    }
}
