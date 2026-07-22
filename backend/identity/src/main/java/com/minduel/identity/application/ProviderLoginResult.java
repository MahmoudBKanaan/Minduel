package com.minduel.identity.application;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ProviderLoginResult(
        UUID accountId,
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        UUID sessionId,
        OnboardingState onboardingState,
        Map<String, String> requiredPolicyVersions) {
    public ProviderLoginResult {
        requiredPolicyVersions = Map.copyOf(requiredPolicyVersions);
    }

    public enum OnboardingState {
        REQUIRES_POLICIES,
        REQUIRES_PROFILE,
        REQUIRES_ASSESSMENT,
        COMPLETE
    }
}
