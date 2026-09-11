package com.minduel.battle.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetMediaGrantRequest(
        @NotNull UUID participantSessionId,
        @NotBlank @Size(max = 64) String clientProtocolVersion,

        @NotBlank @Size(min = 86, max = 512) @Pattern(regexp = "^p256\\.[A-Za-z0-9_-]{80,500}$") String e2eePublicKey) {}
