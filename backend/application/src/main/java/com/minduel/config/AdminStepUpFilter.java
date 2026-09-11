package com.minduel.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.security.AdminPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Enforces fresh step-up authentication for the high-risk operations in the admin contract. */
final class AdminStepUpFilter extends OncePerRequestFilter {
    private final Clock clock;
    private final ObjectMapper mapper;

    AdminStepUpFilter(Clock clock, ObjectMapper mapper) {
        this.clock = clock;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!requiresStepUp(request)) {
            chain.doFilter(request, response);
            return;
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.getPrincipal() instanceof AdminPrincipal principal
                && principal.hasStepUpAt(clock.instant())) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(403);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(
                response.getOutputStream(),
                Map.of(
                        "type", "about:blank",
                        "title", "Step-up authentication required",
                        "status", 403,
                        "code", "ADMIN_STEP_UP_REQUIRED",
                        "correlationId", "unavailable"));
    }

    static boolean requiresStepUp(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getRequestURI();
        if ("DELETE".equals(method) && path.matches("/admin/v1/sessions/[^/]+")) return true;
        if (("PATCH".equals(method) || "PUT".equals(method)) && path.startsWith("/admin/v1/configuration")) return true;
        if (!"POST".equals(method)) return false;
        return path.matches("/admin/v1/content/[^/]+/[^/]+/(approve|activate|suspend|retire)")
                || path.matches("/admin/v1/content/releases/[^/]+/approve")
                || path.matches("/admin/v1/moderation/cases/[^/]+/actions")
                || path.matches("/admin/v1/moderation/cases/[^/]+/sanctions")
                || path.matches("/admin/v1/moderation/appeals/[^/]+/decision")
                || path.matches("/admin/v1/privacy/requests/[^/]+/complete")
                || path.matches("/admin/v1/privacy/holds(/[^/]+/(review|release))?")
                || path.matches("/admin/v1/support/accounts/[^/]+/revoke-sessions")
                || path.equals("/admin/v1/operations/admissions")
                || path.equals("/admin/v1/access-reviews")
                || path.equals("/admin/v1/release-evidence");
    }
}
