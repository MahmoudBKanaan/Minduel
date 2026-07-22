package com.minduel.battle.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record GetMediaGrantRequest(
        @NotNull UUID participantSessionId,
        @NotBlank @Size(max = 64) String clientProtocolVersion,
        @NotBlank @Size(min = 32, max = 4096) String e2eePublicKey) {}
