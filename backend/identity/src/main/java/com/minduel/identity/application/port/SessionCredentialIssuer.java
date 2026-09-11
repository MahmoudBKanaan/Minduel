package com.minduel.identity.application.port;

import java.time.Instant;
import java.util.UUID;

/** Issues access/refresh credential material for a newly created session. */
public interface SessionCredentialIssuer {
    IssuedCredentials issue(UUID accountId, UUID sessionId, Instant now);

    record IssuedCredentials(
            String accessToken, Instant accessTokenExpiresAt, String refreshToken, byte[] refreshTokenHash) {
        public IssuedCredentials {
            refreshTokenHash = refreshTokenHash.clone();
        }

        @Override
        public byte[] refreshTokenHash() {
            return refreshTokenHash.clone();
        }
    }
}
