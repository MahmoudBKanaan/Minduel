package com.minduel.matchmaking.application;

import java.time.OffsetDateTime;

public record CancelQueueResult(boolean cancelled, OffsetDateTime cooldownUntil) {}
