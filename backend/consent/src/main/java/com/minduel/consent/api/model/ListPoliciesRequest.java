package com.minduel.consent.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotNull;

@Generated("minduel-openapi-contract")
public record ListPoliciesRequest(@NotNull Language language) {
    public enum Language {
        en,
        ar
    }
}
