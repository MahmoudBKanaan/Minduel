package com.minduel.consent.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Generated("minduel-openapi-contract")
public record RecordConsentRequest(
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{2,63}$") String consentType,

        @NotBlank @Size(max = 64) String policyVersion,
        @NotNull Decision decision,
        @NotNull Language language,

        @NotBlank @Size(max = 128) @Pattern(regexp = "^[A-Za-z0-9._:/~-]+$") String evidenceContext) {
    public enum Decision {
        ACCEPT,
        WITHDRAW
    }

    public enum Language {
        en,
        ar
    }
}
