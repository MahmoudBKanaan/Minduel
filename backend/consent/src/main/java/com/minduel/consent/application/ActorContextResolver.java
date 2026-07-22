package com.minduel.consent.application;

import java.util.Optional;

public interface ActorContextResolver {
    ActorContext resolve(Optional<String> clientCorrelationId);
}
