package com.minduel.identity.api;

import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.ActorContextResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public final class HttpActorContextResolver implements ActorContextResolver {
    private final HttpServletRequest request;

    public HttpActorContextResolver(HttpServletRequest request) {
        this.request = request;
    }

    @Override
    public ActorContext resolve(Optional<String> clientCorrelationId) {
        return new ActorContext(
                CorrelationIds.acceptOrGenerate(clientCorrelationId.orElse(null)),
                Optional.empty(),
                request.getRemoteAddr());
    }
}
