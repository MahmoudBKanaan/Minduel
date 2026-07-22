package com.minduel.identity.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record MagicLinkRedeemRequest(
        @NotBlank @Size(max = 4096) String token,
        @NotNull UUID deviceId,
        @NotBlank @Size(max = 100) String deviceName) {}
