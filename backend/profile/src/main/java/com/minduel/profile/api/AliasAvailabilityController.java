package com.minduel.profile.api;

import com.minduel.profile.application.ActorContext;
import com.minduel.profile.application.ActorContextResolver;
import com.minduel.profile.domain.Alias;
import com.minduel.profile.domain.ParticipantProfileRepository;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/profile/alias-availability")
@Validated
public class AliasAvailabilityController {
    private final ParticipantProfileRepository profiles;
    private final ActorContextResolver actorContexts;

    public AliasAvailabilityController(ParticipantProfileRepository profiles, ActorContextResolver actorContexts) {
        this.profiles = profiles;
        this.actorContexts = actorContexts;
    }

    @GetMapping
    public ResponseEntity<AliasAvailabilityResponse> check(
            @RequestParam @Size(min = 3, max = 30) String alias,
            @RequestHeader(value = "X-Correlation-Id", required = false) String clientCorrelationId) {
        ActorContext actor = actorContexts.resolve(Optional.ofNullable(clientCorrelationId));
        Alias validated = Alias.of(alias);
        boolean available = profiles.findByCanonicalAlias(validated.canonical())
                .map(existing ->
                        actor.accountId().filter(existing.accountId()::equals).isPresent())
                .orElse(true);
        return ResponseEntity.ok()
                .header("X-Correlation-Id", actor.correlationId().toString())
                .body(new AliasAvailabilityResponse(validated.display(), available));
    }

    public record AliasAvailabilityResponse(String normalizedAlias, boolean available) {}
}
