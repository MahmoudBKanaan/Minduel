package com.minduel.profile.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record DeleteBlockRequest(@NotNull UUID blockId) {}
