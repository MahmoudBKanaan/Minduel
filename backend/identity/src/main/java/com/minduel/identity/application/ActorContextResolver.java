package com.minduel.identity.application;

import java.util.Optional;

public interface ActorContextResolver {
    ActorContext resolve(Optional<String> clientCorrelationId);
}
