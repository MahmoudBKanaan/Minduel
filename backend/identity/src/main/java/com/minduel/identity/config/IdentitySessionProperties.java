package com.minduel.identity.config;

import java.time.Duration;
import java.util.Objects;

/**
 * Typed production session/token policy (KB identity security). Values are validated against hard
 * maxima; runtime code must read lifetimes only from this type (or Minduel production config that
 * feeds it), never hard-code alternate TTLs in call sites.
 */
public final class IdentitySessionProperties {
    /** Maximum access-token lifetime permitted in production. */
    public static final Duration ACCESS_TOKEN_MAX_LIFETIME = Duration.ofMinutes(10);

    /** Maximum refresh-session lifetime permitted in production. */
    public static final Duration REFRESH_SESSION_MAX_LIFETIME = Duration.ofDays(30);

    private final Duration accessTokenLifetime;
    private final Duration refreshSessionLifetime;
    private final boolean rotateRefreshOnEveryRefresh;

    public IdentitySessionProperties(
            Duration accessTokenLifetime, Duration refreshSessionLifetime, boolean rotateRefreshOnEveryRefresh) {
        this.accessTokenLifetime = requirePositiveAtMost(
                accessTokenLifetime, ACCESS_TOKEN_MAX_LIFETIME, "accessTokenLifetime");
        this.refreshSessionLifetime = requirePositiveAtMost(
                refreshSessionLifetime, REFRESH_SESSION_MAX_LIFETIME, "refreshSessionLifetime");
        if (!rotateRefreshOnEveryRefresh) {
            throw new IllegalArgumentException(
                    "rotateRefreshOnEveryRefresh must be true in production policy");
        }
        this.rotateRefreshOnEveryRefresh = true;
    }

    public static IdentitySessionProperties productionDefaults() {
        return new IdentitySessionProperties(
                ACCESS_TOKEN_MAX_LIFETIME, REFRESH_SESSION_MAX_LIFETIME, true);
    }

    public Duration accessTokenLifetime() {
        return accessTokenLifetime;
    }

    public Duration refreshSessionLifetime() {
        return refreshSessionLifetime;
    }

    public boolean rotateRefreshOnEveryRefresh() {
        return rotateRefreshOnEveryRefresh;
    }

    private static Duration requirePositiveAtMost(Duration value, Duration max, String name) {
        Objects.requireNonNull(value, name);
        if (value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + " must be positive");
        }
        if (value.compareTo(max) > 0) {
            throw new IllegalArgumentException(name + " must be <= " + max);
        }
        return value;
    }
}
