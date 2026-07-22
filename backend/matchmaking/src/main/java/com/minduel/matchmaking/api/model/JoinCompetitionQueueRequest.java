package com.minduel.matchmaking.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record JoinCompetitionQueueRequest(
        @NotNull UUID competitionVersionId,
        @NotNull Language language,
        @NotBlank String protocolVersion,
        boolean microphoneReady,
        @NotNull NetworkClass networkClass) {
    public enum Language {
        en,
        ar
    }

    public enum NetworkClass {
        LOW,
        MEDIUM,
        HIGH
    }
}
