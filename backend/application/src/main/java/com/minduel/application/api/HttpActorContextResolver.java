package com.minduel.application.api;

import com.minduel.application.application.ActorContext;
import com.minduel.application.application.ActorContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Request-scoped context adapter for the public operational-status endpoint. */
@Component("applicationHttpActorContextResolver")
public final class HttpActorContextResolver implements ActorContextResolver {
    private final HttpServletRequest request;

    public HttpActorContextResolver(HttpServletRequest request) {
        this.request = request;
    }

    @Override
    public ActorContext resolve(Optional<String> correlationId) {
        UUID resolved = correlationId
                .filter(value -> !value.isBlank())
                .map(UUID::fromString)
                .orElseGet(UUID::randomUUID);
        return new ActorContext(resolved, request.getRemoteAddr());
    }
}
