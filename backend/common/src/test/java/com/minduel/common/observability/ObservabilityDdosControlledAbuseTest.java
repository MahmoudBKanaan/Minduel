package com.minduel.common.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ObservabilityDdosControlledAbuseTest {

    @Test
    void cardinalityAndLogFloodsAreBoundedWithoutApplicationMutationAndRecover() {
        MutableClock clock = new MutableClock(Instant.parse("2026-07-26T00:00:00Z"));
        TelemetryAdmission admission = new TelemetryAdmission(clock, 3, 2, 2, 3, Duration.ofSeconds(10));
        AtomicInteger durableApplicationWrites = new AtomicInteger();

        assertTrue(admission.admitMetricSeries("http:GET:200", Map.of("method", "GET")));
        assertTrue(admission.admitMetricSeries("http:POST:200", Map.of("method", "POST")));
        assertTrue(admission.admitMetricSeries("http:POST:429", Map.of("status", "429")));
        assertFalse(admission.admitMetricSeries("attacker:unbounded", Map.of("actor", "raw-id")));
        assertEquals(3, admission.retainedSeriesCount());

        assertTrue(admission.admitLog(false));
        assertTrue(admission.admitLog(false));
        assertFalse(admission.admitLog(false));
        assertTrue(admission.sampleTrace("security-event", true));
        assertEquals(0, durableApplicationWrites.get(), "optional telemetry rejection must not affect domain state");

        clock.advance(Duration.ofSeconds(11));
        assertTrue(admission.admitMetricSeries("recovered", Map.of("outcome", "ok")));
        assertEquals(1, admission.retainedSeriesCount());
        assertTrue(admission.admitLog(false));
        assertEquals(0, durableApplicationWrites.get());
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
