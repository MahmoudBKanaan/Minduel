package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.http.server.observation.ServerRequestObservationConvention;

/**
 * Ticket 2061: emit representative {@code http.server.requests} events and assert the allowed label
 * set and absence of prohibited high-cardinality / sensitive values (KB NFR-016 / NFR-037).
 */
class HttpServerRequestsMetricTest {

    private static final Set<String> PROHIBITED_LABEL_KEYS = Set.of(
            "accountId",
            "account_id",
            "userId",
            "alias",
            "vector",
            "affinity_vector",
            "report_note",
            "token",
            "path",
            "exception",
            "uri_raw");

    private ServerRequestObservationConvention convention;
    private MeterFilter filter;
    private SimpleMeterRegistry registry;

    @BeforeEach
    void setUp() {
        HttpServerRequestsMetricsConfig config = new HttpServerRequestsMetricsConfig();
        convention = config.minduelServerRequestObservationConvention();
        filter = config.minduelHttpServerRequestsMeterFilter();
        registry = new SimpleMeterRegistry();
        registry.config().meterFilter(filter);
    }

    @Test
    void representativeEventsExposeOnlyAllowedLabels() {
        emitHttpEvent("GET", "/api/v1/status", "/api/v1/status", 200, Duration.ofMillis(12));
        emitHttpEvent("POST", "/api/v1/reports", "/api/v1/reports", 201, Duration.ofMillis(40));
        emitHttpEvent(
                "GET",
                "/api/v1/profiles/{accountId}",
                "/api/v1/profiles/550e8400-e29b-41d4-a716-446655440000",
                404,
                Duration.ofMillis(8));

        assertFalse(registry.getMeters().isEmpty());
        for (Meter meter : registry.getMeters()) {
            if (!HttpServerRequestsMetrics.METRIC_NAME.equals(meter.getId().getName())) {
                continue;
            }
            Set<String> keys = tagKeys(meter.getId());
            assertEquals(HttpServerRequestsMetrics.ALLOWED_LABELS, keys);
            for (String prohibited : PROHIBITED_LABEL_KEYS) {
                assertFalse(keys.contains(prohibited), "must not emit label " + prohibited);
            }
            for (Tag tag : meter.getId().getTags()) {
                assertFalse(
                        HttpServerRequestsMetrics.isForbiddenLabelValue(tag.getValue()),
                        "forbidden value on " + tag.getKey() + "=" + tag.getValue());
                assertFalse(containsUuid(tag.getValue()), "raw UUID leaked in " + tag);
                assertFalse(tag.getValue().toLowerCase().contains("token"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("report_note"), tag.toString());
                assertFalse(tag.getValue().toLowerCase().contains("alias="), tag.toString());
            }
        }
    }

    @Test
    void observationConventionRejectsSensitiveHighCardinalityTags() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getMethod()).thenReturn("GET");
        when(request.getRequestURI())
                .thenReturn("/api/v1/accounts/550e8400-e29b-41d4-a716-446655440000?alias=ShadowKnight");
        when(request.getAttribute("org.springframework.web.servlet.HandlerMapping.bestMatchingPattern"))
                .thenReturn(null);
        when(response.getStatus()).thenReturn(200);

        ServerRequestObservationContext context = new ServerRequestObservationContext(request, response);
        KeyValues low = convention.getLowCardinalityKeyValues(context);
        KeyValues high = convention.getHighCardinalityKeyValues(context);

        Set<String> keys = StreamSupport.stream(low.spliterator(), false)
                .map(KeyValue::getKey)
                .collect(Collectors.toSet());
        assertEquals(HttpServerRequestsMetrics.ALLOWED_LABELS, keys);
        assertTrue(high.stream().findAny().isEmpty());

        String uri = value(low, "uri");
        assertEquals("/api/v1/accounts/{id}", uri);
        assertFalse(uri.contains("550e8400"));
        assertFalse(uri.contains("ShadowKnight"));
        assertEquals("2xx", value(low, "status"));
        assertEquals("GET", value(low, "method"));
    }

    @Test
    void meterFilterStripsProhibitedKeysAndValuesFromDirtyRegistration() {
        Timer.builder(HttpServerRequestsMetrics.METRIC_NAME)
                .tags(
                        "method",
                        "POST",
                        "uri",
                        "/x/550e8400-e29b-41d4-a716-446655440000",
                        "status",
                        "500",
                        "accountId",
                        "550e8400-e29b-41d4-a716-446655440000",
                        "alias",
                        "CoolPlayer",
                        "report_note",
                        "private narrative",
                        "token",
                        "secret-value",
                        "affinity_vector",
                        "[0.1,0.2]")
                .register(registry)
                .record(5, TimeUnit.MILLISECONDS);

        Meter meter = registry.get(HttpServerRequestsMetrics.METRIC_NAME).timer();
        Set<String> keys = tagKeys(meter.getId());
        assertEquals(HttpServerRequestsMetrics.ALLOWED_LABELS, keys);
        assertEquals("POST", meter.getId().getTag("method"));
        assertEquals("5xx", meter.getId().getTag("status"));
        assertEquals("/x/{id}", meter.getId().getTag("uri"));
        for (Tag tag : meter.getId().getTags()) {
            assertFalse(HttpServerRequestsMetrics.isForbiddenLabelValue(tag.getValue()));
        }
    }

    private void emitHttpEvent(String method, String pattern, String rawUri, int status, Duration latency) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        when(request.getMethod()).thenReturn(method);
        when(request.getRequestURI()).thenReturn(rawUri);
        when(request.getAttribute("org.springframework.web.servlet.HandlerMapping.bestMatchingPattern"))
                .thenReturn(pattern);
        when(response.getStatus()).thenReturn(status);

        ServerRequestObservationContext context = new ServerRequestObservationContext(request, response);
        if (pattern != null) {
            context.setPathPattern(pattern);
        }
        KeyValues low = convention.getLowCardinalityKeyValues(context);

        Tags tags = Tags.empty();
        for (KeyValue kv : low) {
            tags = tags.and(kv.getKey(), kv.getValue());
        }
        // Intentionally attempt to register prohibited tags; filter must drop them.
        tags = tags.and("accountId", "550e8400-e29b-41d4-a716-446655440000")
                .and("alias", "ShadowKnight")
                .and("token", "bearer-abc")
                .and("report_note", "should-not-appear");

        Timer.builder(HttpServerRequestsMetrics.METRIC_NAME)
                .tags(tags)
                .register(registry)
                .record(latency);
    }

    private static Set<String> tagKeys(Meter.Id id) {
        Set<String> keys = new HashSet<>();
        id.getTags().forEach(t -> keys.add(t.getKey()));
        return keys;
    }

    private static String value(KeyValues keyValues, String key) {
        return StreamSupport.stream(keyValues.spliterator(), false)
                .filter(kv -> key.equals(kv.getKey()))
                .map(KeyValue::getValue)
                .findFirst()
                .orElseThrow();
    }

    private static boolean containsUuid(String value) {
        return value != null
                && value.matches("(?s).*[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}.*");
    }
}
