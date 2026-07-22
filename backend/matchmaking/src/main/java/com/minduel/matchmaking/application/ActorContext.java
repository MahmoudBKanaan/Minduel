package com.minduel.matchmaking.application;

import java.util.Optional;
import java.util.UUID;

public record ActorContext(UUID correlationId, Optional<UUID> accountId, String clientAddress) {
    public ActorContext {
        accountId = accountId == null ? Optional.empty() : accountId;
    }
}
