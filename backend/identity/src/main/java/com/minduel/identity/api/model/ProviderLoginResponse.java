package com.minduel.identity.api.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record ProviderLoginResponse(
        UUID accountId,
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        UUID sessionId,
        OnboardingState onboardingState,
        Map<String, String> requiredPolicyVersions) {
    public ProviderLoginResponse {
        requiredPolicyVersions = Map.copyOf(requiredPolicyVersions);
    }

    public enum OnboardingState {
        REQUIRES_POLICIES,
        REQUIRES_PROFILE,
        REQUIRES_ASSESSMENT,
        COMPLETE
    }
}
