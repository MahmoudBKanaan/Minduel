package com.minduel.privacy.application;

import java.util.Optional;

public interface ActorContextResolver {
    ActorContext resolve(Optional<String> correlationId);
}
