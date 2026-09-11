package com.minduel.application.application;

import java.util.HashSet;

public interface GetOperationalStatusUseCase {
    /** Public, side-effect-free compatibility query; no participant ownership is applicable. */
    default OperationalStatusResult get(GetOperationalStatusQuery query, ActorContext actor) {
        if (query == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Query and request context required");
        }
        OperationalStatusResult result = getCurrentStatus(query, actor);
        if (result == null
                || result.degradedFeatures() == null
                || result.degradedFeatures().size() > 32
                || new HashSet<>(result.degradedFeatures()).size()
                        != result.degradedFeatures().size()
                || result.degradedFeatures().stream()
                        .anyMatch(key -> key == null || !key.matches("^[A-Z][A-Z0-9_]{1,63}$"))
                || result.minimumProtocolVersion() == null
                || result.minimumProtocolVersion().isBlank()
                || result.minimumProtocolVersion().length() > 64
                || result.serverTime() == null
                || result.messageKey() == null
                || !result.messageKey().matches("^[a-z][a-z0-9_.-]{1,127}$")) {
            throw new StateConflictException();
        }
        return result;
    }

    OperationalStatusResult getCurrentStatus(GetOperationalStatusQuery query, ActorContext actor);
}
