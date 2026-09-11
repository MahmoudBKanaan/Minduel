package com.minduel.privacy.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Generated("minduel-openapi-contract")
public record RequestDeletionRequest(
        @Size(max = 4000) String reason,
        @NotBlank @Size(max = 4096) String recentAuthenticationToken,
        @NotBlank String confirmationText) {}
