package com.minduel.safety.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record CreateReportRequest(
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,63}$") String reasonCode,

        @NotNull ContextType contextType,
        UUID battleId,
        @NotNull UUID targetParticipantId,
        @NotNull @Size(max = 4000) String note,
        boolean blockAlso) {
    public enum ContextType {
        BATTLE,
        PROFILE,
        HISTORY
    }
}
