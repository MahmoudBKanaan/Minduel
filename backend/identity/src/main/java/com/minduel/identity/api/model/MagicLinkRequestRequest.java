package com.minduel.identity.api.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record MagicLinkRequestRequest(
        @NotBlank @Email @Size(min = 3, max = 254) String email,
        @NotNull Language language,
        @NotBlank @Size(max = 256) String redirectNonce) {
    public enum Language {
        en,
        ar
    }
}
