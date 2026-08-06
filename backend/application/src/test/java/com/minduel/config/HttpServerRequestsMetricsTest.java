package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class HttpServerRequestsMetricsTest {

    @Test
    void metricNameAndAllowedLabelsAreFixed() {
        assertEquals("http.server.requests", HttpServerRequestsMetrics.METRIC_NAME);
        assertEquals(Set.of("method", "uri", "status"), HttpServerRequestsMetrics.ALLOWED_LABELS);
        assertTrue(HttpServerRequestsMetrics.isAllowedLabel("method"));
        assertTrue(HttpServerRequestsMetrics.isAllowedLabel("uri"));
        assertTrue(HttpServerRequestsMetrics.isAllowedLabel("status"));
        assertFalse(HttpServerRequestsMetrics.isAllowedLabel("accountId"));
        assertFalse(HttpServerRequestsMetrics.isAllowedLabel("path"));
        assertFalse(HttpServerRequestsMetrics.isAllowedLabel("exception"));
        assertFalse(HttpServerRequestsMetrics.isAllowedLabel("uri_raw"));
        assertFalse(HttpServerRequestsMetrics.isAllowedLabel(null));
    }

    @Test
    void statusClassBucketsNotFullCodes() {
        assertEquals("1xx", HttpServerRequestsMetrics.statusClass(100));
        assertEquals("2xx", HttpServerRequestsMetrics.statusClass(200));
        assertEquals("2xx", HttpServerRequestsMetrics.statusClass(204));
        assertEquals("3xx", HttpServerRequestsMetrics.statusClass(301));
        assertEquals("4xx", HttpServerRequestsMetrics.statusClass(404));
        assertEquals("5xx", HttpServerRequestsMetrics.statusClass(503));
        assertEquals("unknown", HttpServerRequestsMetrics.statusClass(0));
        assertEquals("unknown", HttpServerRequestsMetrics.statusClass(999));
        assertEquals("unknown", HttpServerRequestsMetrics.statusClassFromResponse(null));
        assertEquals("2xx", HttpServerRequestsMetrics.statusClassFromResponse(201));
    }

    @Test
    void methodLabelIsLowCardinality() {
        assertEquals("GET", HttpServerRequestsMetrics.methodLabel("get"));
        assertEquals("POST", HttpServerRequestsMetrics.methodLabel("POST"));
        assertEquals("OTHER", HttpServerRequestsMetrics.methodLabel(null));
        assertEquals("OTHER", HttpServerRequestsMetrics.methodLabel(""));
        assertEquals("OTHER", HttpServerRequestsMetrics.methodLabel("CUSTOM_SMUGGLE_ID"));
        assertEquals("OTHER", HttpServerRequestsMetrics.methodLabel("GET /x?token=abc"));
    }

    @Test
    void routeTemplatePrefersPatternOverRawPath() {
        String pattern = "/api/v1/profiles/{accountId}";
        String raw = "/api/v1/profiles/550e8400-e29b-41d4-a716-446655440000";
        assertEquals(pattern, HttpServerRequestsMetrics.routeTemplate(pattern, raw));
    }

    @Test
    void routeTemplateCollapsesRawPathIds() {
        String raw = "/api/v1/battles/550e8400-e29b-41d4-a716-446655440000/rounds/12";
        // long numeric 12 is only 2 digits — not collapsed; UUID is collapsed
        assertEquals("/api/v1/battles/{id}/rounds/12", HttpServerRequestsMetrics.routeTemplate(null, raw));
        assertEquals(
                "/api/v1/accounts/{id}", HttpServerRequestsMetrics.routeTemplate(null, "/api/v1/accounts/1234567890"));
    }

    @Test
    void routeTemplateStripsQueryAndRejectsSensitiveMaterial() {
        assertEquals(
                "/api/v1/status", HttpServerRequestsMetrics.routeTemplate(null, "/api/v1/status?alias=ShadowKnight"));
        // Forbidden whole-value / note-like strings become UNKNOWN
        assertEquals(
                HttpServerRequestsMetrics.UNKNOWN_ROUTE,
                HttpServerRequestsMetrics.routeTemplate(null, "report_note=harassment details here"));
        assertEquals(
                HttpServerRequestsMetrics.UNKNOWN_ROUTE,
                HttpServerRequestsMetrics.routeTemplate(null, "bearer supersecrettokenvalue"));
    }

    @Test
    void forbiddenLabelValuesCoverKbSensitiveClasses() {
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue(null));
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue(""));
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue("550e8400-e29b-41d4-a716-446655440000"));
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue("account_id=abc-123"));
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue("affinity_vector=[0.1,0.2]"));
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue("alias=CoolPlayer"));
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue("report_note=threat text"));
        assertTrue(
                HttpServerRequestsMetrics.isForbiddenLabelValue("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signaturepart"));
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue("access_token=abc"));
        assertTrue(HttpServerRequestsMetrics.isForbiddenLabelValue("a".repeat(200)));

        assertFalse(HttpServerRequestsMetrics.isForbiddenLabelValue("/api/v1/status"));
        assertFalse(HttpServerRequestsMetrics.isForbiddenLabelValue("/api/v1/profiles/{accountId}"));
        assertFalse(HttpServerRequestsMetrics.isForbiddenLabelValue("2xx"));
        assertFalse(HttpServerRequestsMetrics.isForbiddenLabelValue("GET"));
    }

    @Test
    void collapsePathIdsDoesNotLeaveRawUuids() {
        String collapsed = HttpServerRequestsMetrics.collapsePathIds("/x/550e8400-e29b-41d4-a716-446655440000/y");
        assertEquals("/x/{id}/y", collapsed);
        assertFalse(HttpServerRequestsMetrics.containsRawIdSegment(collapsed));
        assertTrue(HttpServerRequestsMetrics.containsRawIdSegment("/x/550e8400-e29b-41d4-a716-446655440000/y"));
    }
}
