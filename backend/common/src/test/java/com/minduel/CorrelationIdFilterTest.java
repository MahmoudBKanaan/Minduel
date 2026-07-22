package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.context.CorrelationIdFilter;
import com.minduel.common.id.UuidV7;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class CorrelationIdFilterTest {

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void validHeaderIsAcceptedAndWrittenToMdcAndResponse() throws Exception {
        UUID inbound = UuidV7.newId();
        AtomicReference<String> seenInChain = new AtomicReference<>();
        RecordingResponse response = new RecordingResponse();
        CorrelationIdFilter filter = new CorrelationIdFilter();

        filter.doFilter(
                new StubRequest(Map.of(CorrelationIdFilter.HEADER_NAME, inbound.toString())),
                response,
                (req, res) -> seenInChain.set(MDC.get(CorrelationIdFilter.MDC_KEY)));

        assertEquals(inbound.toString(), seenInChain.get());
        assertEquals(inbound.toString(), response.headers.get(CorrelationIdFilter.HEADER_NAME));
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY), "MDC must be cleared after filter");
    }

    @Test
    void missingHeaderGeneratesUuidV7() throws Exception {
        RecordingResponse response = new RecordingResponse();
        AtomicReference<String> seen = new AtomicReference<>();
        new CorrelationIdFilter()
                .doFilter(
                        new StubRequest(Map.of()),
                        response,
                        (req, res) -> seen.set(MDC.get(CorrelationIdFilter.MDC_KEY)));

        assertNotNull(seen.get());
        assertEquals(7, UUID.fromString(seen.get()).version());
        assertEquals(seen.get(), response.headers.get(CorrelationIdFilter.HEADER_NAME));
        assertTrue(UuidV7.isCanonicalV7(seen.get()));
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    @Test
    void invalidHeaderIsRejectedAndReplacedWithGeneratedV7() throws Exception {
        RecordingResponse response = new RecordingResponse();
        AtomicReference<String> seen = new AtomicReference<>();
        new CorrelationIdFilter()
                .doFilter(
                        new StubRequest(Map.of(CorrelationIdFilter.HEADER_NAME, "NOT-A-UUID")),
                        response,
                        (req, res) -> seen.set(MDC.get(CorrelationIdFilter.MDC_KEY)));

        assertNotNull(seen.get());
        assertNotEquals("NOT-A-UUID", seen.get());
        assertTrue(UuidV7.isCanonicalV7(seen.get()));
        assertEquals(seen.get(), response.headers.get(CorrelationIdFilter.HEADER_NAME));
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    @Test
    void uppercaseNonCanonicalIsTreatedAsInvalid() throws Exception {
        UUID v7 = UuidV7.newId();
        RecordingResponse response = new RecordingResponse();
        AtomicReference<String> seen = new AtomicReference<>();
        new CorrelationIdFilter()
                .doFilter(
                        new StubRequest(Map.of(
                                CorrelationIdFilter.HEADER_NAME, v7.toString().toUpperCase())),
                        response,
                        (req, res) -> seen.set(MDC.get(CorrelationIdFilter.MDC_KEY)));

        assertNotEquals(v7.toString().toUpperCase(), seen.get());
        assertTrue(UuidV7.isCanonicalV7(seen.get()));
    }

    @Test
    void threadReuseDoesNotLeakPreviousCorrelationId() throws Exception {
        CorrelationIdFilter filter = new CorrelationIdFilter();
        UUID first = UuidV7.newId();
        RecordingResponse response1 = new RecordingResponse();
        filter.doFilter(
                new StubRequest(Map.of(CorrelationIdFilter.HEADER_NAME, first.toString())),
                response1,
                (req, res) -> assertEquals(first.toString(), MDC.get(CorrelationIdFilter.MDC_KEY)));
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));

        // Simulate container thread reuse with a different request and no header.
        RecordingResponse response2 = new RecordingResponse();
        AtomicReference<String> second = new AtomicReference<>();
        filter.doFilter(
                new StubRequest(Map.of()), response2, (req, res) -> second.set(MDC.get(CorrelationIdFilter.MDC_KEY)));

        assertNotNull(second.get());
        assertNotEquals(first.toString(), second.get());
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    @Test
    void mdcIsClearedEvenWhenChainThrows() {
        CorrelationIdFilter filter = new CorrelationIdFilter();
        RecordingResponse response = new RecordingResponse();
        try {
            filter.doFilter(new StubRequest(Map.of()), response, (req, res) -> {
                throw new ServletException("boom");
            });
        } catch (ServletException | IOException expected) {
            // expected
        }
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    /** Minimal request stub — only header access is required. */
    private static final class StubRequest implements HttpServletRequest {
        private final Map<String, String> headers;

        private StubRequest(Map<String, String> headers) {
            this.headers = headers;
        }

        @Override
        public String getHeader(String name) {
            return headers.get(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            String value = headers.get(name);
            return value == null
                    ? Collections.emptyEnumeration()
                    : Collections.enumeration(Collections.singletonList(value));
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            return Collections.enumeration(headers.keySet());
        }

        // --- unused servlet methods ---
        @Override
        public Object getAttribute(String name) {
            return null;
        }

        @Override
        public Enumeration<String> getAttributeNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public String getCharacterEncoding() {
            return "UTF-8";
        }

        @Override
        public void setCharacterEncoding(String env) {}

        @Override
        public int getContentLength() {
            return 0;
        }

        @Override
        public long getContentLengthLong() {
            return 0;
        }

        @Override
        public String getContentType() {
            return null;
        }

        @Override
        public jakarta.servlet.ServletInputStream getInputStream() {
            return null;
        }

        @Override
        public String getParameter(String name) {
            return null;
        }

        @Override
        public Enumeration<String> getParameterNames() {
            return Collections.emptyEnumeration();
        }

        @Override
        public String[] getParameterValues(String name) {
            return null;
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            return Map.of();
        }

        @Override
        public String getProtocol() {
            return "HTTP/1.1";
        }

        @Override
        public String getScheme() {
            return "https";
        }

        @Override
        public String getServerName() {
            return "localhost";
        }

        @Override
        public int getServerPort() {
            return 443;
        }

        @Override
        public java.io.BufferedReader getReader() {
            return null;
        }

        @Override
        public String getRemoteAddr() {
            return "127.0.0.1";
        }

        @Override
        public String getRemoteHost() {
            return "localhost";
        }

        @Override
        public void setAttribute(String name, Object o) {}

        @Override
        public void removeAttribute(String name) {}

        @Override
        public java.util.Locale getLocale() {
            return java.util.Locale.ROOT;
        }

        @Override
        public Enumeration<java.util.Locale> getLocales() {
            return Collections.emptyEnumeration();
        }

        @Override
        public boolean isSecure() {
            return true;
        }

        @Override
        public jakarta.servlet.RequestDispatcher getRequestDispatcher(String path) {
            return null;
        }

        @Override
        public int getRemotePort() {
            return 0;
        }

        @Override
        public String getLocalName() {
            return "localhost";
        }

        @Override
        public String getLocalAddr() {
            return "127.0.0.1";
        }

        @Override
        public int getLocalPort() {
            return 443;
        }

        @Override
        public jakarta.servlet.ServletContext getServletContext() {
            return null;
        }

        @Override
        public jakarta.servlet.AsyncContext startAsync() {
            throw new UnsupportedOperationException();
        }

        @Override
        public jakarta.servlet.AsyncContext startAsync(ServletRequest r, ServletResponse s) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isAsyncStarted() {
            return false;
        }

        @Override
        public boolean isAsyncSupported() {
            return false;
        }

        @Override
        public jakarta.servlet.AsyncContext getAsyncContext() {
            return null;
        }

        @Override
        public jakarta.servlet.DispatcherType getDispatcherType() {
            return jakarta.servlet.DispatcherType.REQUEST;
        }

        @Override
        public String getRequestId() {
            return "";
        }

        @Override
        public String getProtocolRequestId() {
            return "";
        }

        @Override
        public jakarta.servlet.ServletConnection getServletConnection() {
            return null;
        }

        @Override
        public String getAuthType() {
            return null;
        }

        @Override
        public jakarta.servlet.http.Cookie[] getCookies() {
            return new jakarta.servlet.http.Cookie[0];
        }

        @Override
        public long getDateHeader(String name) {
            return -1;
        }

        @Override
        public int getIntHeader(String name) {
            return -1;
        }

        @Override
        public String getMethod() {
            return "GET";
        }

        @Override
        public String getPathInfo() {
            return null;
        }

        @Override
        public String getPathTranslated() {
            return null;
        }

        @Override
        public String getContextPath() {
            return "";
        }

        @Override
        public String getQueryString() {
            return null;
        }

        @Override
        public String getRemoteUser() {
            return null;
        }

        @Override
        public boolean isUserInRole(String role) {
            return false;
        }

        @Override
        public java.security.Principal getUserPrincipal() {
            return null;
        }

        @Override
        public String getRequestedSessionId() {
            return null;
        }

        @Override
        public String getRequestURI() {
            return "/";
        }

        @Override
        public StringBuffer getRequestURL() {
            return new StringBuffer("https://localhost/");
        }

        @Override
        public String getServletPath() {
            return "";
        }

        @Override
        public jakarta.servlet.http.HttpSession getSession(boolean create) {
            return null;
        }

        @Override
        public jakarta.servlet.http.HttpSession getSession() {
            return null;
        }

        @Override
        public String changeSessionId() {
            return null;
        }

        @Override
        public boolean isRequestedSessionIdValid() {
            return false;
        }

        @Override
        public boolean isRequestedSessionIdFromCookie() {
            return false;
        }

        @Override
        public boolean isRequestedSessionIdFromURL() {
            return false;
        }

        @Override
        public boolean authenticate(HttpServletResponse response) {
            return false;
        }

        @Override
        public void login(String username, String password) {}

        @Override
        public void logout() {}

        @Override
        public java.util.Collection<jakarta.servlet.http.Part> getParts() {
            return java.util.List.of();
        }

        @Override
        public jakarta.servlet.http.Part getPart(String name) {
            return null;
        }

        @Override
        public <T extends jakarta.servlet.http.HttpUpgradeHandler> T upgrade(Class<T> handlerClass) {
            return null;
        }
    }

    private static final class RecordingResponse implements HttpServletResponse {
        private final Map<String, String> headers = new HashMap<>();

        @Override
        public void setHeader(String name, String value) {
            headers.put(name, value);
        }

        @Override
        public void addHeader(String name, String value) {
            headers.put(name, value);
        }

        @Override
        public String getHeader(String name) {
            return headers.get(name);
        }

        @Override
        public java.util.Collection<String> getHeaders(String name) {
            String v = headers.get(name);
            return v == null ? java.util.List.of() : java.util.List.of(v);
        }

        @Override
        public java.util.Collection<String> getHeaderNames() {
            return headers.keySet();
        }

        @Override
        public String getCharacterEncoding() {
            return "UTF-8";
        }

        @Override
        public String getContentType() {
            return null;
        }

        @Override
        public jakarta.servlet.ServletOutputStream getOutputStream() {
            return null;
        }

        @Override
        public java.io.PrintWriter getWriter() {
            return null;
        }

        @Override
        public void setCharacterEncoding(String charset) {}

        @Override
        public void setContentLength(int len) {}

        @Override
        public void setContentLengthLong(long len) {}

        @Override
        public void setContentType(String type) {}

        @Override
        public void setBufferSize(int size) {}

        @Override
        public int getBufferSize() {
            return 0;
        }

        @Override
        public void flushBuffer() {}

        @Override
        public void resetBuffer() {}

        @Override
        public boolean isCommitted() {
            return false;
        }

        @Override
        public void reset() {}

        @Override
        public void setLocale(java.util.Locale loc) {}

        @Override
        public java.util.Locale getLocale() {
            return java.util.Locale.ROOT;
        }

        @Override
        public void addCookie(jakarta.servlet.http.Cookie cookie) {}

        @Override
        public boolean containsHeader(String name) {
            return headers.containsKey(name);
        }

        @Override
        public String encodeURL(String url) {
            return url;
        }

        @Override
        public String encodeRedirectURL(String url) {
            return url;
        }

        @Override
        public void sendError(int sc, String msg) {}

        @Override
        public void sendError(int sc) {}

        @Override
        public void sendRedirect(String location) {}

        @Override
        public void sendRedirect(String location, int sc, boolean clearBuffer) {}

        @Override
        public void setDateHeader(String name, long date) {}

        @Override
        public void addDateHeader(String name, long date) {}

        @Override
        public void setIntHeader(String name, int value) {}

        @Override
        public void addIntHeader(String name, int value) {}

        @Override
        public void setStatus(int sc) {}

        @Override
        public int getStatus() {
            return 200;
        }
    }
}
