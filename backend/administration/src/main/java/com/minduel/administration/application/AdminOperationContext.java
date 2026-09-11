package com.minduel.administration.application;

import com.minduel.administration.security.AdminPrincipal;
import com.minduel.common.context.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import java.util.UUID;

/** Server-derived actor/correlation data plus the administrator's declared business purpose. */
public record AdminOperationContext(AdminPrincipal actor, String purpose, UUID correlationId) {
    public AdminOperationContext {
        Objects.requireNonNull(actor, "actor");
        purpose = Objects.requireNonNull(purpose, "purpose").strip();
        Objects.requireNonNull(correlationId, "correlationId");
        if (purpose.isEmpty() || purpose.length() > 100) {
            throw new IllegalArgumentException("admin purpose must contain 1..100 characters");
        }
    }

    public static AdminOperationContext from(AdminPrincipal actor, String purpose, HttpServletRequest request) {
        Object value = request.getAttribute(CorrelationIdFilter.REQUEST_ATTRIBUTE);
        if (!(value instanceof UUID correlationId)) {
            throw new IllegalStateException("correlation ID is unavailable");
        }
        return new AdminOperationContext(actor, purpose, correlationId);
    }
}
