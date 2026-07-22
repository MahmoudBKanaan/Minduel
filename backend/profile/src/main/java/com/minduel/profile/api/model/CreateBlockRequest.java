package com.minduel.profile.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record CreateBlockRequest(
        @NotNull UUID targetParticipantId,
        @NotNull ContextType contextType,
        @NotNull UUID contextId) {
    public enum ContextType {
        BATTLE,
        REPORT,
        HISTORY
    }
}
