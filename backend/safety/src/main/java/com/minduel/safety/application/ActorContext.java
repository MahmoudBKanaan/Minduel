package com.minduel.safety.application;

import java.util.Optional;
import java.util.UUID;

public record ActorContext(
        UUID correlationId, Optional<UUID> accountId, Optional<UUID> participantId, String clientAddress) {
    public ActorContext {
        accountId = accountId == null ? Optional.empty() : accountId;
        participantId = participantId == null ? Optional.empty() : participantId;
    }

    public ActorContext(UUID correlationId, Optional<UUID> accountId, String clientAddress) {
        this(correlationId, accountId, Optional.empty(), clientAddress);
    }
}
