package com.minduel.profile.application;

import com.minduel.profile.domain.Alias;
import com.minduel.profile.domain.ParticipantProfileRepository;
import java.util.Objects;
import org.springframework.stereotype.Service;

/** Owner-aware alias uniqueness check (KB FR-004). */
@Service
public class CheckAliasAvailabilityUseCase {
    private final ParticipantProfileRepository profiles;

    public CheckAliasAvailabilityUseCase(ParticipantProfileRepository profiles) {
        this.profiles = Objects.requireNonNull(profiles, "profiles");
    }

    public boolean available(Alias alias, ActorContext actor) {
        Objects.requireNonNull(alias, "alias");
        Objects.requireNonNull(actor, "actor");
        return profiles.findByCanonicalAlias(alias.canonical())
                .map(existing ->
                        actor.accountId().filter(existing.accountId()::equals).isPresent())
                .orElse(true);
    }
}
