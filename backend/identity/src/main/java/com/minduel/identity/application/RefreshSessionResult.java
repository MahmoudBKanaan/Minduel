package com.minduel.identity.application;

import java.time.Instant;
import java.util.UUID;

public record RefreshSessionResult(
        String accessToken, Instant accessTokenExpiresAt, String refreshToken, UUID sessionId) {}
