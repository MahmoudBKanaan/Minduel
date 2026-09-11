package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.config.MeterFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.observation.ServerRequestObservationContext;

class HttpServerRequestsMetricsConfigTest {

    private final HttpServerRequestsMetricsConfig config = new HttpServerRequestsMetricsConfig();

    @Test
    void observationConventionUsesMetricNameAndOnlyAllowedLabels() {
        var convention = config.minduelServerRequestObservationConvention();
        assertEquals(HttpServerRequestsMetrics.METRIC_NAME, convention.getName());

        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getMethod()).thenReturn("POST");
        when(request.getAttribute("org.springframework.web.servlet.HandlerMapping.bestMatchingPattern"))
                .thenReturn("/api/v1/reports");
        when(request.getRequestURI()).thenReturn("/api/v1/reports");
        when(response.getStatus()).thenReturn(201);

        ServerRequestObservationContext context = new ServerRequestObservationContext(request, response);
        context.setPathPattern("/api/v1/reports");
        KeyValues low = convention.getLowCardinalityKeyValues(context);
        KeyValues high = convention.getHighCardinalityKeyValues(context);

        Set<String> keys = keyNames(low);
        assertEquals(
                Set.of(
                        HttpServerRequestsMetrics.LABEL_METHOD,
                        HttpServerRequestsMetrics.LABEL_URI,
                        HttpServerRequestsMetrics.LABEL_STATUS),
                keys);
        assertEquals("POST", valueOf(low, "method"));
        assertEquals("/api/v1/reports", valueOf(low, "uri"));
        assertEquals("2xx", valueOf(low, "status"));
        assertFalse(high.stream().findAny().isPresent());
    }

    @Test
    void observationConventionCollapsesRawPathWhenPatternMissing() {
        var convention = config.minduelServerRequestObservationConvention();
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getMethod()).thenReturn("GET");
        when(request.getAttribute("org.springframework.web.servlet.HandlerMapping.bestMatchingPattern"))
                .thenReturn(null);
        when(request.getRequestURI()).thenReturn("/api/v1/accounts/550e8400-e29b-41d4-a716-446655440000");
        when(response.getStatus()).thenReturn(404);

        ServerRequestObservationContext context = new ServerRequestObservationContext(request, response);
        context.setPathPattern(null);
        KeyValues low = convention.getLowCardinalityKeyValues(context);
        assertEquals("/api/v1/accounts/{id}", valueOf(low, "uri"));
        assertEquals("4xx", valueOf(low, "status"));
        assertFalse(valueOf(low, "uri").contains("550e8400"));
    }

    @Test
    void meterFilterDropsDisallowedTagsAndSensitiveValues() {
        MeterFilter filter = config.minduelHttpServerRequestsMeterFilter();
        Meter.Id dirty = new Meter.Id(
                HttpServerRequestsMetrics.METRIC_NAME,
                Tags.of(
                        "method",
                        "GET",
                        "uri",
                        "/api/v1/x/550e8400-e29b-41d4-a716-446655440000",
                        "status",
                        "404",
                        "exception",
                        "None",
                        "accountId",
                        "550e8400-e29b-41d4-a716-446655440000",
                        "alias",
                        "ShadowKnight",
                        "report_note",
                        "private narrative",
                        "token",
                        "secret-token-value"),
                null,
                null,
                Meter.Type.TIMER);

        Meter.Id cleaned = filter.map(dirty);
        Set<String> keys = new HashSet<>();
        cleaned.getTags().forEach(t -> keys.add(t.getKey()));
        assertEquals(
                Set.of(
                        HttpServerRequestsMetrics.LABEL_METHOD,
                        HttpServerRequestsMetrics.LABEL_URI,
                        HttpServerRequestsMetrics.LABEL_STATUS),
                keys);
        assertEquals("GET", cleaned.getTag("method"));
        assertEquals("4xx", cleaned.getTag("status"));
        assertEquals("/api/v1/x/{id}", cleaned.getTag("uri"));
        assertFalse(cleaned.getTags().stream().anyMatch(t -> "accountId".equals(t.getKey())));
        assertFalse(cleaned.getTags().stream().anyMatch(t -> "alias".equals(t.getKey())));
        assertFalse(cleaned.getTags().stream().anyMatch(t -> "report_note".equals(t.getKey())));
        assertFalse(cleaned.getTags().stream().anyMatch(t -> "token".equals(t.getKey())));
        assertFalse(cleaned.getTags().stream().anyMatch(t -> "exception".equals(t.getKey())));
    }

    @Test
    void meterFilterLeavesOtherMetricsUntouched() {
        MeterFilter filter = config.minduelHttpServerRequestsMeterFilter();
        Meter.Id other = new Meter.Id(
                "jvm.memory.used", Tags.of("area", "heap", "id", "G1 Old Gen"), null, null, Meter.Type.GAUGE);
        assertEquals(other, filter.map(other));
    }

    @Test
    void sanitiseExistingTagMapsFullStatusToClass() {
        assertEquals("2xx", HttpServerRequestsMetricsConfig.sanitiseExistingTag("status", "200"));
        assertEquals("5xx", HttpServerRequestsMetricsConfig.sanitiseExistingTag("status", "5xx"));
        assertEquals("unknown", HttpServerRequestsMetricsConfig.sanitiseExistingTag("status", "OK"));
        assertEquals("POST", HttpServerRequestsMetricsConfig.sanitiseExistingTag("method", "post"));
    }

    private static Set<String> keyNames(KeyValues keyValues) {
        return StreamSupport.stream(keyValues.spliterator(), false)
                .map(KeyValue::getKey)
                .collect(Collectors.toSet());
    }

    private static String valueOf(KeyValues keyValues, String key) {
        return StreamSupport.stream(keyValues.spliterator(), false)
                .filter(kv -> key.equals(kv.getKey()))
                .map(KeyValue::getValue)
                .findFirst()
                .orElseThrow();
    }
}
