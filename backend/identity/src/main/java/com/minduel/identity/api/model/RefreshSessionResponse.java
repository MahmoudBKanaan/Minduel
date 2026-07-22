package com.minduel.identity.api.model;

import java.time.Instant;
import java.util.UUID;
import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record RefreshSessionResponse(
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        UUID sessionId) {}
