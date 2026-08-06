package com.minduel.safety.application;

/**
 * Report submission rejected by rate limit (KB report creation anti-abuse).
 *
 * <p>User-facing text must never disclose exact thresholds or remaining quota.
 */
public final class ReportRateLimitedException extends RuntimeException {
    public ReportRateLimitedException() {
        super(ReportRateLimitService.SAFE_USER_FACING_MESSAGE);
    }

    public ReportRateLimitedException(String safeMessage) {
        super(
                safeMessage == null || safeMessage.isBlank()
                        ? ReportRateLimitService.SAFE_USER_FACING_MESSAGE
                        : safeMessage);
    }
}
