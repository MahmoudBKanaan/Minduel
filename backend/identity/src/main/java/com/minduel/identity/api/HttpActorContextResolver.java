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
        Object authenticatedAccount = request.getAttribute("minduel.authenticatedAccountId");
        String propagatedCorrelation = clientCorrelationId.orElseGet(
                () -> String.valueOf(request.getAttribute("com.minduel.common.context.CorrelationIdFilter.id")));
        return new ActorContext(
                CorrelationIds.acceptOrGenerate(propagatedCorrelation),
                authenticatedAccount instanceof java.util.UUID id ? Optional.of(id) : Optional.empty(),
                request.getRemoteAddr());
    }
}
