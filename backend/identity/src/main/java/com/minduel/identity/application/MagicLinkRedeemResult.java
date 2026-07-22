package com.minduel.identity.application;

import java.time.Instant;
import java.util.UUID;

public record MagicLinkRedeemResult(
        UUID accountId,
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        UUID sessionId,
        OnboardingState onboardingState) {
    public enum OnboardingState {
        REQUIRES_POLICIES,
        REQUIRES_PROFILE,
        REQUIRES_ASSESSMENT,
        COMPLETE
    }
}
