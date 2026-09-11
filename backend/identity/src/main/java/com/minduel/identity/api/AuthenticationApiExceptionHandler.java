package com.minduel.identity.api;

import com.minduel.identity.api.model.ApiProblem;
import com.minduel.identity.application.AuthenticationFailureException;
import com.minduel.identity.application.ObjectForbiddenException;
import com.minduel.identity.application.StateConflictException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = {AuthenticationController.class, SessionController.class})
public final class AuthenticationApiExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiProblem> validation(MethodArgumentNotValidException exception, HttpServletRequest request) {
        List<ApiProblem.FieldError> fields = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiProblem.FieldError(error.getField(), "INVALID", "Invalid value"))
                .toList();
        return problem(400, "INVALID_REQUEST", "Request validation failed", false, fields, request);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HandlerMethodValidationException.class})
    ResponseEntity<ApiProblem> invalidTransport(HttpServletRequest request) {
        return problem(400, "INVALID_REQUEST", "Request validation failed", false, List.of(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiProblem> invalidArgument(HttpServletRequest request) {
        return problem(400, "INVALID_REQUEST", "Request validation failed", false, List.of(), request);
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<ApiProblem> unauthenticated(HttpServletRequest request) {
        return problem(401, "AUTHENTICATION_FAILED", "Authentication failed", false, List.of(), request);
    }

    @ExceptionHandler(ObjectForbiddenException.class)
    ResponseEntity<ApiProblem> forbidden(HttpServletRequest request) {
        return problem(403, "OBJECT_FORBIDDEN", "Operation forbidden", false, List.of(), request);
    }

    @ExceptionHandler(StateConflictException.class)
    ResponseEntity<ApiProblem> conflict(HttpServletRequest request) {
        return problem(409, "STATE_CONFLICT", "Account state conflict", false, List.of(), request);
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<ApiProblem> internal(HttpServletRequest request) {
        return problem(500, "INTERNAL_ERROR", "An internal error occurred", true, List.of(), request);
    }

    private static ResponseEntity<ApiProblem> problem(
            int status,
            String code,
            String detail,
            boolean retryable,
            List<ApiProblem.FieldError> fields,
            HttpServletRequest request) {
        String correlationId;
        try {
            correlationId = CorrelationIds.acceptOrGenerate(request.getHeader("X-Correlation-Id"))
                    .toString();
        } catch (IllegalArgumentException ignored) {
            correlationId = CorrelationIds.acceptOrGenerate(null).toString();
        }
        ApiProblem body = new ApiProblem(
                "https://problems.minduel.invalid/" + code.toLowerCase(Locale.ROOT),
                code.replace('_', ' '),
                status,
                code,
                detail,
                correlationId,
                retryable,
                null,
                null,
                null,
                fields);
        return ResponseEntity.status(status)
                .header("X-Correlation-Id", correlationId)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(body);
    }
}
