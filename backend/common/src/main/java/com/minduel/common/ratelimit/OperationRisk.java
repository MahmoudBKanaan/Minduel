package com.minduel.common.ratelimit;

/**
 * Risk class for rate-limit failure policy.
 *
 * <ul>
 *   <li>{@link #HIGH_RISK} — fail closed when Redis is unavailable (deny).
 *   <li>{@link #LOW_RISK_READ} — fail open with a bounded local fallback for read paths only.
 * </ul>
 */
public enum OperationRisk {
    HIGH_RISK,
    LOW_RISK_READ
}
