package com.minduel.matchmaking.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;

@Generated("minduel-openapi-contract")
public record CancelQueueResponse(boolean cancelled, OffsetDateTime cooldownUntil) {}
