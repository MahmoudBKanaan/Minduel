package com.minduel.config;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Local SMTP preview only; never created in a production runtime. */
@Component
@Profile("local")
@ConditionalOnProperty(prefix = "minduel.authentication", name = "local-provider-enabled", havingValue = "true")
public final class LocalEmailCodeCapture {
    private final Clock clock;
    private final ConcurrentHashMap<UUID, CapturedCode> codes = new ConcurrentHashMap<>();

    public LocalEmailCodeCapture(Clock clock) {
        this.clock = clock;
    }

    public void record(UUID challengeId, String code, Instant expiresAt) {
        codes.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(clock.instant()));
        codes.put(challengeId, new CapturedCode(code, expiresAt));
    }

    public String find(UUID challengeId) {
        var captured = codes.get(challengeId);
        if (captured == null) return null;
        if (!captured.expiresAt().isAfter(clock.instant())) {
            codes.remove(challengeId, captured);
            return null;
        }
        return captured.code();
    }

    private record CapturedCode(String code, Instant expiresAt) {
        @Override
        public String toString() {
            return "CapturedCode[redacted]";
        }
    }
}
