package com.minduel.consent.api;

import com.minduel.consent.api.model.ApiProblem;
import com.minduel.consent.application.AuthenticationFailureException;
import com.minduel.consent.application.ObjectForbiddenException;
import com.minduel.consent.application.StateConflictException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {PolicyController.class, ConsentController.class})
public final class PolicyApiExceptionHandler {
    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        MethodArgumentTypeMismatchException.class,
        HandlerMethodValidationException.class,
        IllegalArgumentException.class
    })
    ResponseEntity<ApiProblem> validation(HttpServletRequest request) {
        return problem(400, "INVALID_REQUEST", "Request validation failed", false, request);
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<ApiProblem> unauthenticated(HttpServletRequest request) {
        return problem(401, "AUTHENTICATION_FAILED", "Authentication failed", false, request);
    }

    @ExceptionHandler(ObjectForbiddenException.class)
    ResponseEntity<ApiProblem> forbidden(HttpServletRequest request) {
        return problem(403, "OBJECT_FORBIDDEN", "Operation forbidden", false, request);
    }

    @ExceptionHandler(StateConflictException.class)
    ResponseEntity<ApiProblem> conflict(HttpServletRequest request) {
        return problem(409, "STATE_CONFLICT", "Policy state conflict", false, request);
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<ApiProblem> internal(HttpServletRequest request) {
        return problem(500, "INTERNAL_ERROR", "An internal error occurred", true, request);
    }

    private static ResponseEntity<ApiProblem> problem(
            int status, String code, String detail, boolean retryable, HttpServletRequest request) {
        String candidate = request.getHeader("X-Correlation-Id");
        String correlationId;
        try {
            correlationId = candidate == null
                    ? UUID.randomUUID().toString()
                    : UUID.fromString(candidate).toString();
        } catch (IllegalArgumentException ignored) {
            correlationId = UUID.randomUUID().toString();
        }
        ApiProblem body = new ApiProblem(
                "https://problems.minduel.invalid/" + code.toLowerCase(java.util.Locale.ROOT),
                code.replace('_', ' '),
                status,
                code,
                detail,
                correlationId,
                retryable,
                List.of());
        return ResponseEntity.status(status)
                .header("X-Correlation-Id", correlationId)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(body);
    }
}
