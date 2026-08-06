package com.minduel.testsupport.fakes;

/**
 * Deterministic failure modes for external-system fakes (ticket 2170).
 *
 * <p>Adapters honour the mode on every call after {@code setFailureMode} so integration tests can
 * rehearse timeouts, auth failures and dependency outages without real Google/FCM/KMS/etc.
 */
public enum FailureMode {
    /** Happy path — always succeed with synthetic data. */
    NONE,
    /** Simulated network/API timeout. */
    TIMEOUT,
    /** Credential or signature rejected. */
    UNAUTHORIZED,
    /** Dependency unavailable / 5xx-style failure. */
    UNAVAILABLE,
    /** Malformed or rejected request payload. */
    INVALID_ARGUMENT,
    /** Rate limit or quota exceeded. */
    RATE_LIMITED,
    /** Permanent not-found (secret, key, registration). */
    NOT_FOUND
}
