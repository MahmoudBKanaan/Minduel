package com.minduel.matchmaking.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

@Generated("minduel-openapi-contract")
public record JoinRandomQueueRequest(
        @NotNull Language language,
        @NotBlank String protocolVersion,
        @NotNull List<String> contentBoundaries,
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
