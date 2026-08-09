package com.minduel.battle.application;

import java.util.UUID;

public record GetMediaGrantCommand(
        UUID battleId,
        UUID participantSessionId,
        String clientProtocolVersion,
        String e2eePublicKey,
        String idempotencyKey) {
    public GetMediaGrantCommand {
        if (battleId == null || participantSessionId == null)
            throw new IllegalArgumentException("Identifiers required");
        if (clientProtocolVersion == null || clientProtocolVersion.isBlank() || clientProtocolVersion.length() > 64) {
            throw new IllegalArgumentException("Supported client protocol version required");
        }
        if (e2eePublicKey == null
                || !e2eePublicKey.matches("^p256\\.[A-Za-z0-9_-]{80,500}$")
                || e2eePublicKey.length() > 512) {
            throw new IllegalArgumentException("Valid P-256 E2EE public key required");
        }
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9._:-]{16,128}$")) {
            throw new IllegalArgumentException("Valid idempotency key required");
        }
    }
}
