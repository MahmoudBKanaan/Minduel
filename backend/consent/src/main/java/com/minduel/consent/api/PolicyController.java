package com.minduel.consent.api;

import com.minduel.consent.api.model.ListPoliciesRequest;
import com.minduel.consent.api.model.ListPoliciesResponse;
import com.minduel.consent.application.ActorContext;
import com.minduel.consent.application.ActorContextResolver;
import com.minduel.consent.application.ListActivePoliciesUseCase;
import com.minduel.consent.application.ListPoliciesQuery;
import com.minduel.consent.application.ListPoliciesResult;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/policies")
public final class PolicyController {
    private final ListActivePoliciesUseCase listPolicies;
    private final ActorContextResolver actorContexts;

    public PolicyController(ListActivePoliciesUseCase listPolicies, ActorContextResolver actorContexts) {
        this.listPolicies = listPolicies;
        this.actorContexts = actorContexts;
    }

    @GetMapping
    public ResponseEntity<ListPoliciesResponse> listPolicies(
            @RequestParam("language") ListPoliciesRequest.Language language,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        ListPoliciesRequest request = new ListPoliciesRequest(language);
        ListPoliciesResult result = listPolicies.list(
                new ListPoliciesQuery(
                        ListPoliciesQuery.Language.valueOf(request.language().name())),
                actor);
        ListPoliciesResponse response = new ListPoliciesResponse(result.policies().stream()
                .map(policy -> new ListPoliciesResponse.Policy(
                        ListPoliciesResponse.Type.valueOf(policy.type().name()),
                        policy.version(),
                        policy.title(),
                        policy.body(),
                        policy.mandatory(),
                        policy.publishedAt(),
                        policy.hash()))
                .toList());
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(response);
    }
}
