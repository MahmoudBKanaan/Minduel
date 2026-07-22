package com.minduel.common.context;

import com.minduel.common.id.UuidV7;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.slf4j.MDC;

/**
 * Ensures every HTTP request has a UUID v7 correlation id (NFR-016): reads a valid inbound header,
 * otherwise generates one; places it in MDC and the response header; always clears MDC afterward.
 */
public final class CorrelationIdFilter implements Filter {
    public static final String HEADER_NAME = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!(request instanceof HttpServletRequest httpRequest)
                || !(response instanceof HttpServletResponse httpResponse)) {
            chain.doFilter(request, response);
            return;
        }

        UUID correlationId = resolveCorrelationId(httpRequest.getHeader(HEADER_NAME));
        String canonical = correlationId.toString();
        MDC.put(MDC_KEY, canonical);
        httpResponse.setHeader(HEADER_NAME, canonical);
        try {
            chain.doFilter(request, response);
        } finally {
            // Always clear so container thread reuse cannot leak correlation state.
            MDC.remove(MDC_KEY);
        }
    }

    /**
     * Returns a parsed UUID v7 when the header is present and valid; otherwise generates a new id.
     * Invalid or non-v7 values are discarded (not trusted).
     */
    static UUID resolveCorrelationId(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return UuidV7.newId();
        }
        try {
            return UuidV7.parse(headerValue.trim());
        } catch (RuntimeException ex) {
            return UuidV7.newId();
        }
    }

    /** Current correlation id from MDC, if any. */
    public static String currentFromMdc() {
        return MDC.get(MDC_KEY);
    }
}
