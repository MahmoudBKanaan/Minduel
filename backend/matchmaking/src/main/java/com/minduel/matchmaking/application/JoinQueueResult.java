package com.minduel.matchmaking.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record JoinQueueResult(UUID queueMembershipId, OffsetDateTime joinedAt, String partition) {}
