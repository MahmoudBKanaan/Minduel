package com.minduel.safety.application;

import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Severe bidirectional matching exclusion (KB §15 / pair separation).
 *
 * <p>Independent of ordinary profile blocks: creates a durable, canonically ordered pair exclusion
 * that prevents rematching both ways. Used for serious safety outcomes (strikes/collusion/sanctions).
 */
@Service
public final class PairExclusionService {
    /** Default severe exclusion duration when not permanent. */
    public static final Duration DEFAULT_SEVERE_DURATION = Duration.ofDays(365);

    public record SevereExclusionCommand(
            UUID accountA,
            UUID accountB,
            UUID sourceCaseId,
            /** Null endsAt means open-ended severe exclusion. */
            Instant expiresAt) {
        public SevereExclusionCommand {
            Objects.requireNonNull(accountA, "accountA");
            Objects.requireNonNull(accountB, "accountB");
            Objects.requireNonNull(sourceCaseId, "sourceCaseId");
            if (accountA.equals(accountB)) {
                throw new IllegalArgumentException("pair accounts must differ");
            }
        }
    }

    public record ExclusionResult(PairExclusion exclusion, boolean alreadyActive) {}

    private final PairExclusionRepository exclusions;
    private final ModerationCaseRepository cases;
    private final Clock clock;

    public PairExclusionService(
            PairExclusionRepository exclusions, ModerationCaseRepository cases, Clock clock) {
        this.exclusions = Objects.requireNonNull(exclusions, "exclusions");
        this.cases = Objects.requireNonNull(cases, "cases");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Creates a severe bidirectional exclusion tied to a moderation case. Idempotent when an active
     * pair already exists.
     */
    @Transactional
    public ExclusionResult createSevereExclusion(SevereExclusionCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        // Actor must be authenticated staff path when used from admin; report path may pass system
        actor.accountId().orElseThrow(AuthenticationFailureException::new);

        ModerationCase moderationCase =
                cases.findById(command.sourceCaseId()).orElseThrow(ObjectForbiddenException::new);

        UUID low = command.accountA().compareTo(command.accountB()) < 0
                ? command.accountA()
                : command.accountB();
        UUID high = command.accountA().compareTo(command.accountB()) < 0
                ? command.accountB()
                : command.accountA();

        Optional<PairExclusion> existing = exclusions.findActivePair(low, high);
        if (existing.isPresent()) {
            return new ExclusionResult(existing.get(), true);
        }

        Instant now = clock.instant();
        Instant expires = command.expiresAt();
        if (expires != null && !expires.isAfter(now)) {
            throw new IllegalArgumentException("expiresAt must be in the future");
        }

        PairExclusion recorded = exclusions.record(PairExclusion.ordered(
                UUID.randomUUID(),
                command.accountA(),
                command.accountB(),
                moderationCase.id(),
                true,
                now,
                expires));
        return new ExclusionResult(recorded, false);
    }

    /** Permanent severe exclusion (no expiry). */
    @Transactional
    public ExclusionResult createPermanentSevereExclusion(
            UUID accountA, UUID accountB, UUID sourceCaseId, ActorContext actor) {
        return createSevereExclusion(
                new SevereExclusionCommand(accountA, accountB, sourceCaseId, null), actor);
    }

    /** Default-duration severe exclusion (365 days). */
    @Transactional
    public ExclusionResult createDefaultSevereExclusion(
            UUID accountA, UUID accountB, UUID sourceCaseId, ActorContext actor) {
        Instant expires = clock.instant().plus(DEFAULT_SEVERE_DURATION);
        return createSevereExclusion(
                new SevereExclusionCommand(accountA, accountB, sourceCaseId, expires), actor);
    }

    public boolean isPairExcluded(UUID accountA, UUID accountB, Instant at) {
        Objects.requireNonNull(accountA, "accountA");
        Objects.requireNonNull(accountB, "accountB");
        Objects.requireNonNull(at, "at");
        UUID low = accountA.compareTo(accountB) < 0 ? accountA : accountB;
        UUID high = accountA.compareTo(accountB) < 0 ? accountB : accountA;
        return exclusions
                .findActivePair(low, high)
                .filter(PairExclusion::active)
                .filter(e -> e.expiresAt() == null || !e.expiresAt().isBefore(at))
                .isPresent();
    }

    /**
     * Severe pair exclusion blocks every matching path (random queue, competition queue, discovery,
     * rematch and direct invite). Path is accepted for audit clarity; eligibility is path-agnostic.
     */
    public boolean blocksMatchingPath(UUID accountA, UUID accountB, Instant at, MatchingPath path) {
        Objects.requireNonNull(path, "path");
        return isPairExcluded(accountA, accountB, at);
    }

    /** True when the pair is excluded on all known {@link MatchingPath} values. */
    public boolean blocksEveryMatchingPath(UUID accountA, UUID accountB, Instant at) {
        for (MatchingPath path : MatchingPath.values()) {
            if (!blocksMatchingPath(accountA, accountB, at, path)) {
                return false;
            }
        }
        return isPairExcluded(accountA, accountB, at);
    }

    public List<PairExclusion> activeExclusionsFor(UUID accountId, Instant at) {
        return exclusions.findActiveForAccount(accountId, at);
    }

    /**
     * Ordinary profile blocks must not be confused with severe pair exclusions — this service only
     * writes {@link PairExclusion} rows sourced from moderation cases.
     */
    public boolean isIndependentOfOrdinaryBlocks() {
        return true;
    }
}
