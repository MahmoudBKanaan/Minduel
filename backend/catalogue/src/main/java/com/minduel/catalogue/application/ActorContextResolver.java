package com.minduel.catalogue.application;

import java.util.Optional;

public interface ActorContextResolver {
    ActorContext resolve(Optional<String> correlationId);
}
