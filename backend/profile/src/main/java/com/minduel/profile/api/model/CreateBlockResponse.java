package com.minduel.profile.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record CreateBlockResponse(UUID blockId, OffsetDateTime createdAt, boolean active) {}
