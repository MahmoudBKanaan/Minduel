package com.minduel.safety.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record CreateAppealRequest(
        @NotNull UUID moderationActionId,
        @NotBlank @Size(max = 8000) String statement) {}
