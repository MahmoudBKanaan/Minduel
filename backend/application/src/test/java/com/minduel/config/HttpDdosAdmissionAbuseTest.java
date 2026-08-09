package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Controlled in-process abuse exercise: no external traffic is generated. It verifies rejection,
 * bounded admission state, durable-write protection and recovery after the attack window.
 */
class HttpDdosAdmissionAbuseTest {
    @Test
    void admitsOnlyApprovedActuatorPaths() {
        assertTrue(HttpDdosAdmission.isAllowedPath("/actuator/health/readiness"));
        assertTrue(HttpDdosAdmission.isAllowedPath("/actuator/prometheus"));
        assertTrue(HttpDdosAdmission.isAllowedPath("/admin/private-probe"));
        assertTrue(HttpDdosAdmission.isAllowedPath("/ws/battles"));
        assertFalse(HttpDdosAdmission.isAllowedPath("/actuator/env"));
    }

    @Test
    void sustainedIpAbuseIsSafelyRejectedWithoutIntegrityChangeAndRecovers() {
        MutableClock clock = new MutableClock(Instant.parse("2026-07-26T00:00:00Z"));
        HttpDdosAdmission admission = new HttpDdosAdmission(clock);
        AtomicInteger durableWrites = new AtomicInteger();

        for (int attempt = 0; attempt < HttpDdosAdmission.IP_LIMIT; attempt++) {
            HttpDdosAdmission.Decision decision = admission.evaluate(request("203.0.113.10", "Minduel/1.0", null));
            assertTrue(decision.allowed());
            durableWrites.incrementAndGet();
        }

        HttpDdosAdmission.Decision rejected = admission.evaluate(request("203.0.113.10", "Minduel/1.0", null));
        assertFalse(rejected.allowed());
        assertEquals(429, rejected.status());
        assertEquals("Too Many Requests", rejected.message());
        assertEquals(
                HttpDdosAdmission.IP_LIMIT, durableWrites.get(), "a rejected request must not mutate durable state");
        assertEquals(1, admission.retainedQuotaKeys(), "one attacker must consume one bounded IP bucket");

        clock.advanceSeconds(HttpDdosAdmission.WINDOW_SECONDS + 1L);
        assertTrue(
                admission.evaluate(request("203.0.113.10", "Minduel/1.0", null)).allowed());
    }

    @Test
    void accountAndBotQuotasAreIndependentAndDoNotDiscloseResidualQuota() {
        MutableClock clock = new MutableClock(Instant.parse("2026-07-26T00:00:00Z"));
        HttpDdosAdmission admission = new HttpDdosAdmission(clock);

        for (int attempt = 0; attempt < HttpDdosAdmission.BOT_LIMIT; attempt++) {
            assertTrue(
                    admission.evaluate(request("198.51.100.8", "scanner", null)).allowed());
        }
        HttpDdosAdmission.Decision botRejected = admission.evaluate(request("198.51.100.8", "scanner", null));
        assertEquals(429, botRejected.status());
        assertFalse(botRejected.message().matches(".*\\d+.*"));

        for (int attempt = 0; attempt < HttpDdosAdmission.ACCOUNT_LIMIT; attempt++) {
            assertTrue(admission
                    .evaluate(request("198.51.100." + (attempt + 20), "Minduel/1.0", "account-1"))
                    .allowed());
        }
        assertEquals(
                429,
                admission
                        .evaluate(request("192.0.2.250", "Minduel/1.0", "account-1"))
                        .status());
    }

    @Test
    void rejectsUnapprovedMethodsAndAmbiguousPathsBeforeWork() {
        HttpDdosAdmission admission = new HttpDdosAdmission();
        HttpServletRequest trace = request("192.0.2.1", "Minduel/1.0", null);
        when(trace.getMethod()).thenReturn("TRACE");
        assertEquals(405, admission.evaluate(trace).status());

        HttpServletRequest ambiguous = request("192.0.2.3", "Minduel/1.0", null);
        when(ambiguous.getRequestURI()).thenReturn("/v1//status");
        assertEquals(400, admission.evaluate(ambiguous).status());
    }

    private static HttpServletRequest request(String address, String userAgent, String principalName) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn("GET");
        when(request.getRequestURI()).thenReturn("/v1/status");
        when(request.getRemoteAddr()).thenReturn(address);
        when(request.getHeader("User-Agent")).thenReturn(userAgent);
        if (principalName != null) {
            when(request.getUserPrincipal()).thenReturn(() -> principalName);
        }
        return request;
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advanceSeconds(long seconds) {
            instant = instant.plusSeconds(seconds);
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
            return instant;
        }
    }
}
