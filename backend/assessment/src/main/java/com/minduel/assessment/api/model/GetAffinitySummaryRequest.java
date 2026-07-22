package com.minduel.assessment.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotNull;

@Generated("minduel-openapi-contract")
public record GetAffinitySummaryRequest(@NotNull Language language) {
    public enum Language {
        en,
        ar
    }
}
