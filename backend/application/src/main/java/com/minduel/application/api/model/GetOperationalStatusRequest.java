package com.minduel.application.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Generated("minduel-openapi-contract")
public record GetOperationalStatusRequest(
        @NotBlank @Size(max = 64) String clientProtocolVersion) {}
