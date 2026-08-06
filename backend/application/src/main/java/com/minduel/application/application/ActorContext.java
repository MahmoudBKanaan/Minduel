package com.minduel.application.application;

import java.util.UUID;

public record ActorContext(UUID correlationId, String clientAddress) {}
