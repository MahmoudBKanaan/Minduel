package com.minduel.matchmaking.application;

import java.util.Optional;

public interface ActorContextResolver {
    ActorContext resolve(Optional<String> correlationId);
}
