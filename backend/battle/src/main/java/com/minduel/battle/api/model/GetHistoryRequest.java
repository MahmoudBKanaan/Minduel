package com.minduel.battle.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Generated("minduel-openapi-contract")
public record GetHistoryRequest(
        @Size(max = 512) String cursor,
        @Min(1) @Max(100) int limit,
        @NotNull Language language) {
    public enum Language {
        en,
        ar
    }
}
