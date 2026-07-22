package com.minduel.identity.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record RefreshSessionRequest(
        @NotBlank @Size(max = 4096) String refreshToken,
        @NotNull UUID deviceId) {}
