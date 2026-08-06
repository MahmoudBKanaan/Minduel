package com.minduel.identity.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record ProviderLoginRequest(
        @NotNull Provider provider,
        @NotBlank @Size(max = 16384) String assertion,
        @NotBlank @Size(max = 256) String nonce,
        @NotNull UUID deviceId,
        @NotBlank @Size(max = 100) String deviceName,
        @NotNull Language language) {
    public enum Provider {
        GOOGLE,
        PASSKEY,
        LOCAL
    }

    public enum Language {
        en,
        ar
    }
}
