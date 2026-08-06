package com.minduel.identity.api.model;

import java.util.List;

public record ApiProblem(
        String type,
        String title,
        int status,
        String code,
        String detail,
        String correlationId,
        boolean retryable,
        Integer retryAfterSeconds,
        String currentState,
        Object currentVersion,
        List<FieldError> fieldErrors) {
    public ApiProblem {
        fieldErrors = fieldErrors == null ? null : List.copyOf(fieldErrors);
    }

    public record FieldError(String field, String code, String message) {}
}
