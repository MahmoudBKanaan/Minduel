package com.minduel.config;

import com.minduel.common.context.CorrelationIdFilter;
import com.minduel.common.error.DomainException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Final safe exception boundary for controllers without a more specific module handler. */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalRestProblemAdvice {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalRestProblemAdvice.class);

    @ExceptionHandler({
        MethodArgumentNotValidException.class,
        HandlerMethodValidationException.class,
        MethodArgumentTypeMismatchException.class,
        MissingRequestHeaderException.class,
        HttpMessageNotReadableException.class,
        ConstraintViolationException.class,
        IllegalArgumentException.class
    })
    ResponseEntity<ProblemDetail> validation(Throwable failure, HttpServletRequest request) {
        StackTraceElement origin = failure.getStackTrace().length == 0 ? null : failure.getStackTrace()[0];
        LOG.warn(
                "Request validation rejected correlationId={} failureType={} origin={}",
                correlation(request),
                failure.getClass().getName(),
                origin);
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", false, request);
    }

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> domain(DomainException failure, HttpServletRequest request) {
        return response(
                HttpStatus.valueOf(failure.errorCode().httpStatus()),
                failure.errorCode().name(),
                failure.errorCode().retryable(),
                request);
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<ProblemDetail> runtime(RuntimeException failure, HttpServletRequest request) {
        Classification classification = classify(failure);
        UUID correlation = correlation(request);
        if (classification.status().is5xxServerError()) {
            LOG.error(
                    "Unhandled request failure correlationId={} failureType={}",
                    correlation,
                    failure.getClass().getName());
        }
        return response(classification.status(), classification.code(), classification.retryable(), correlation);
    }

    private static Classification classify(RuntimeException failure) {
        if (failure instanceof com.minduel.matchmaking.application.QueueDeniedException denied) {
            return new Classification(HttpStatus.FORBIDDEN, denied.publicReasonCode(), false);
        }
        String type = failure.getClass().getSimpleName();
        if (type.contains("AuthenticationFailure")) {
            return new Classification(HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", false);
        }
        if (type.contains("ObjectForbidden") || type.contains("Authorization")) {
            return new Classification(HttpStatus.FORBIDDEN, "OBJECT_FORBIDDEN", false);
        }
        if (type.contains("StateConflict") || type.contains("Conflict")) {
            return new Classification(HttpStatus.CONFLICT, "STATE_CONFLICT", false);
        }
        if (type.contains("RateLimit")) {
            return new Classification(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", true);
        }
        return new Classification(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", true);
    }

    private static ResponseEntity<ProblemDetail> response(
            HttpStatus status, String code, boolean retryable, HttpServletRequest request) {
        return response(status, code, retryable, correlation(request));
    }

    private static ResponseEntity<ProblemDetail> response(
            HttpStatus status, String code, boolean retryable, UUID correlation) {
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setType(URI.create("https://problems.minduel.invalid/"
                + code.toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setTitle(code.replace('_', ' '));
        problem.setDetail(status.is5xxServerError() ? "An internal service error occurred" : "Request rejected");
        problem.setProperty("code", code);
        problem.setProperty("correlationId", correlation.toString());
        problem.setProperty("retryable", retryable);
        return ResponseEntity.status(status)
                .header("X-Correlation-Id", correlation.toString())
                .body(problem);
    }

    private static UUID correlation(HttpServletRequest request) {
        Object value = request.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE);
        if (value != null) {
            try {
                return UUID.fromString(value.toString());
            } catch (IllegalArgumentException ignored) {
                // A fresh server correlation is safer than reflecting malformed client input.
            }
        }
        return UUID.randomUUID();
    }

    private record Classification(HttpStatus status, String code, boolean retryable) {}
}
