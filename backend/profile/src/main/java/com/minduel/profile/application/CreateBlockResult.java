package com.minduel.profile.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record CreateBlockResult(UUID blockId, OffsetDateTime createdAt, boolean active) {}
