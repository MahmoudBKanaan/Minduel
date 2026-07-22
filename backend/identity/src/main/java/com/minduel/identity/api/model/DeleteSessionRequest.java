package com.minduel.identity.api.model;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import javax.annotation.processing.Generated;

@Generated("minduel-openapi-contract")
public record DeleteSessionRequest(@NotNull UUID sessionId) {}
