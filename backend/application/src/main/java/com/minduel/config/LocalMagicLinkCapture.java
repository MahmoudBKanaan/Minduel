package com.minduel.config;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Short-lived, one-time bridge from the local SMTP sink to a local Android build. */
public final class LocalMagicLinkCapture {
    private final Clock clock;
    private final Duration timeToLive;
    private final ConcurrentMap<String, CapturedLink> captures = new ConcurrentHashMap<>();

    LocalMagicLinkCapture(Clock clock, Duration timeToLive) {
        this.clock = clock;
        this.timeToLive = timeToLive;
    }

    void record(String email, String redirectNonce, String token) {
        Instant now = clock.instant();
        removeExpired(now);
        captures.put(redirectNonce, new CapturedLink(canonicalEmail(email), token, now.plus(timeToLive)));
    }

    public Optional<String> take(String email, String redirectNonce) {
        Instant now = clock.instant();
        CapturedLink captured = captures.get(redirectNonce);
        if (captured == null) {
            return Optional.empty();
        }
        if (!captured.expiresAt().isAfter(now)) {
            captures.remove(redirectNonce, captured);
            return Optional.empty();
        }
        if (!captured.email().equals(canonicalEmail(email))) {
            return Optional.empty();
        }
        return captures.remove(redirectNonce, captured) ? Optional.of(captured.token()) : Optional.empty();
    }

    private void removeExpired(Instant now) {
        captures.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
    }

    private static String canonicalEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private record CapturedLink(String email, String token, Instant expiresAt) {}
}
