package com.minduel.common.context;

import com.minduel.common.id.UuidV7;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.UUID;
import org.slf4j.MDC;

/**
 * Ensures every HTTP request has a UUID v7 correlation id (NFR-016): reads a valid inbound header,
 * otherwise generates one; places it in MDC and the response header; always clears MDC afterward.
 */
public final class CorrelationIdFilter implements Filter {
    public static final String HEADER_NAME = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";
    public static final String REQUEST_ATTRIBUTE = CorrelationIdFilter.class.getName() + ".id";
    private final Clock clock;

    public CorrelationIdFilter() {
        this(Clock.systemUTC());
    }

    public CorrelationIdFilter(Clock clock) {
        this.clock = java.util.Objects.requireNonNull(clock, "clock");
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!(request instanceof HttpServletRequest httpRequest)
                || !(response instanceof HttpServletResponse httpResponse)) {
            chain.doFilter(request, response);
            return;
        }

        UUID correlationId = resolveCorrelationId(httpRequest.getHeader(HEADER_NAME), clock);
        String canonical = correlationId.toString();
        MDC.put(MDC_KEY, canonical);
        httpRequest.setAttribute(REQUEST_ATTRIBUTE, correlationId);
        httpResponse.setHeader(HEADER_NAME, canonical);
        try {
            chain.doFilter(new CorrelatedRequest(httpRequest, canonical), response);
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
        return resolveCorrelationId(headerValue, Clock.systemUTC());
    }

    static UUID resolveCorrelationId(String headerValue, Clock clock) {
        if (headerValue == null || headerValue.isBlank()) {
            return UuidV7.newId(clock.millis());
        }
        try {
            return UuidV7.parse(headerValue.trim());
        } catch (RuntimeException ex) {
            return UuidV7.newId(clock.millis());
        }
    }

    /** Current correlation id from MDC, if any. */
    public static String currentFromMdc() {
        return MDC.get(MDC_KEY);
    }

    private static final class CorrelatedRequest extends HttpServletRequestWrapper {
        private final String correlationId;

        private CorrelatedRequest(HttpServletRequest request, String correlationId) {
            super(request);
            this.correlationId = correlationId;
        }

        @Override
        public String getHeader(String name) {
            return HEADER_NAME.equalsIgnoreCase(name) ? correlationId : super.getHeader(name);
        }
    }
}
