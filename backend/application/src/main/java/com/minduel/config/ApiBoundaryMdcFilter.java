package com.minduel.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Labels every request without logging credentials or participant/administrator identifiers. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public final class ApiBoundaryMdcFilter extends OncePerRequestFilter {
    static final String MDC_KEY = "apiBoundary";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String boundary = boundary(request.getRequestURI());
        MDC.put(MDC_KEY, boundary);
        response.setHeader("X-Minduel-Api-Boundary", boundary);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_KEY);
        }
    }

    static String boundary(String path) {
        if (path != null && path.startsWith("/admin/v1/")) return "admin";
        if (path != null && (path.startsWith("/v1/") || path.startsWith("/ws"))) return "participant";
        return "internal";
    }
}
