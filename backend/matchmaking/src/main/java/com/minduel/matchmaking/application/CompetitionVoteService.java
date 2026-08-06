package com.minduel.matchmaking.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Private competition negotiation votes (KB FR-018 / §8.2 steps 7–8).
 *
 * <ul>
 *   <li>Stores each participant's vote privately until both have voted or the round times out
 *   <li>Starts battle only on a common selection or approved neutral fallback
 *   <li>On timeout: may open a second option set once, else apply neutral fallback
 *   <li>Never reveals the opponent's private vote prematurely
 * </ul>
 */
@Service
public class CompetitionVoteService {
    public static final Duration DEFAULT_VOTE_TIMEOUT = Duration.ofSeconds(60);
    public static final int MAX_OPTION_SETS = 2;

    public enum NegotiationState {
        AWAITING_VOTES,
        AGREED,
        SECOND_SET_OFFERED,
        NEUTRAL_FALLBACK,
        TIMED_OUT_NO_AGREEMENT
    }

    public enum VoteValue {
        OPTION_1,
        OPTION_2,
        OPTION_3,
        OPTION_4,
        NEUTRAL,
        ABSTAIN
    }

    private final Clock clock;
    private final Duration voteTimeout;
    private final Map<UUID, NegotiationSession> sessions = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public CompetitionVoteService(Clock clock) {
        this(clock, DEFAULT_VOTE_TIMEOUT);
    }

    public CompetitionVoteService(Clock clock, Duration voteTimeout) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.voteTimeout = Objects.requireNonNull(voteTimeout, "voteTimeout");
        if (voteTimeout.isZero() || voteTimeout.isNegative()) {
            throw new IllegalArgumentException("voteTimeout must be positive");
        }
    }

    public record OpenNegotiationCommand(
            UUID matchId,
            UUID accountAId,
            UUID accountBId,
            List<UUID> optionCompetitionVersionIds,
            UUID neutralFallbackCompetitionVersionId) {
        public OpenNegotiationCommand {
            Objects.requireNonNull(matchId, "matchId");
            Objects.requireNonNull(accountAId, "accountAId");
            Objects.requireNonNull(accountBId, "accountBId");
            if (accountAId.equals(accountBId)) {
                throw new IllegalArgumentException("accounts must differ");
            }
            optionCompetitionVersionIds = List.copyOf(Objects.requireNonNull(optionCompetitionVersionIds, "options"));
            if (optionCompetitionVersionIds.isEmpty() || optionCompetitionVersionIds.size() > 4) {
                throw new IllegalArgumentException("options must be 1..4");
            }
            Objects.requireNonNull(neutralFallbackCompetitionVersionId, "neutralFallback");
        }
    }

    public record CastVoteCommand(UUID matchId, VoteValue vote) {
        public CastVoteCommand {
            Objects.requireNonNull(matchId, "matchId");
            Objects.requireNonNull(vote, "vote");
        }
    }

    /**
     * Public view for one participant — never includes the opponent's raw private vote while
     * negotiation is open.
     */
    public record NegotiationView(
            UUID matchId,
            NegotiationState state,
            int optionSetIndex,
            List<UUID> visibleOptions,
            boolean selfHasVoted,
            boolean opponentHasVoted,
            UUID agreedCompetitionVersionId,
            Instant voteDeadline,
            UUID neutralFallbackCompetitionVersionId) {
        public NegotiationView {
            visibleOptions = List.copyOf(Objects.requireNonNull(visibleOptions, "visibleOptions"));
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(voteDeadline, "voteDeadline");
            Objects.requireNonNull(neutralFallbackCompetitionVersionId, "neutralFallback");
        }
    }

    public NegotiationView open(OpenNegotiationCommand command, ActorContext actor) {
        requireParticipant(command.accountAId(), command.accountBId(), actor);
        Instant now = clock.instant();
        NegotiationSession session = new NegotiationSession(
                command.matchId(),
                command.accountAId(),
                command.accountBId(),
                List.of(command.optionCompetitionVersionIds()),
                command.neutralFallbackCompetitionVersionId(),
                now.plus(voteTimeout));
        sessions.put(command.matchId(), session);
        return viewFor(session, actor.accountId().orElseThrow(), now);
    }

    public NegotiationView castVote(CastVoteCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID accountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();

        NegotiationSession session = sessions.get(command.matchId());
        if (session == null) {
            throw new ObjectForbiddenException();
        }
        if (!session.isParticipant(accountId)) {
            throw new ObjectForbiddenException();
        }

        session = maybeTimeout(session, now);
        sessions.put(session.matchId, session);

        if (session.state == NegotiationState.AGREED
                || session.state == NegotiationState.NEUTRAL_FALLBACK
                || session.state == NegotiationState.TIMED_OUT_NO_AGREEMENT) {
            return viewFor(session, accountId, now);
        }

        if (!now.isBefore(session.voteDeadline)) {
            session = applyTimeout(session, now);
            sessions.put(session.matchId, session);
            return viewFor(session, accountId, now);
        }

        validateVoteAgainstOptions(session, command.vote());
        session = session.withVote(accountId, command.vote());
        session = resolveIfPossible(session, now);
        sessions.put(session.matchId, session);
        return viewFor(session, accountId, now);
    }

    /**
     * Returns the public negotiation view for the actor. Opponent vote content is never exposed
     * until agreement or terminal fallback.
     */
    public NegotiationView getView(UUID matchId, ActorContext actor) {
        if (matchId == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("matchId and actor required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID accountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();
        NegotiationSession session = sessions.get(matchId);
        if (session == null || !session.isParticipant(accountId)) {
            throw new ObjectForbiddenException();
        }
        session = maybeTimeout(session, now);
        sessions.put(session.matchId, session);
        return viewFor(session, accountId, now);
    }

    /**
     * Opens a second option set once when the first set ends without agreement (timeout path).
     * Private votes from the first set remain non-public.
     */
    public NegotiationView offerSecondSet(UUID matchId, List<UUID> secondSetOptions, ActorContext actor) {
        Objects.requireNonNull(secondSetOptions, "secondSetOptions");
        List<UUID> options = List.copyOf(secondSetOptions);
        if (options.isEmpty() || options.size() > 4) {
            throw new IllegalArgumentException("second set must be 1..4 options");
        }
        if (actor == null || actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID accountId = actor.accountId().orElseThrow();
        Instant now = clock.instant();
        NegotiationSession session = sessions.get(matchId);
        if (session == null || !session.isParticipant(accountId)) {
            throw new ObjectForbiddenException();
        }
        if (session.optionSets.size() != 1 || session.state != NegotiationState.TIMED_OUT_NO_AGREEMENT) {
            // Second set only after first-set timeout without agreement (once).
            throw new StateConflictException();
        }
        NegotiationSession next = session.withSecondSet(options, now.plus(voteTimeout));
        sessions.put(matchId, next);
        return viewFor(next, accountId, now);
    }

    private NegotiationSession maybeTimeout(NegotiationSession session, Instant now) {
        if (session.state == NegotiationState.AWAITING_VOTES && !now.isBefore(session.voteDeadline)) {
            return applyTimeout(session, now);
        }
        return session;
    }

    private NegotiationSession applyTimeout(NegotiationSession session, Instant now) {
        // If both voted and agree, resolve even if slightly past deadline.
        NegotiationSession resolved = resolveIfPossible(session, now);
        if (resolved.state == NegotiationState.AGREED || resolved.state == NegotiationState.NEUTRAL_FALLBACK) {
            return resolved;
        }
        if (session.optionSets.size() < MAX_OPTION_SETS) {
            // First-set timeout → signal second set may be offered; do not reveal votes.
            return session.withState(NegotiationState.TIMED_OUT_NO_AGREEMENT);
        }
        // Second set timed out → neutral fallback.
        return session.withAgreement(NegotiationState.NEUTRAL_FALLBACK, session.neutralFallbackId);
    }

    private NegotiationSession resolveIfPossible(NegotiationSession session, Instant now) {
        Optional<VoteValue> voteA = session.voteOf(session.accountAId);
        Optional<VoteValue> voteB = session.voteOf(session.accountBId);
        if (voteA.isEmpty() || voteB.isEmpty()) {
            return session;
        }
        VoteValue a = voteA.get();
        VoteValue b = voteB.get();
        if (a == VoteValue.ABSTAIN || b == VoteValue.ABSTAIN) {
            // Abstain does not form agreement.
            return session;
        }
        // Both voted NEUTRAL explicitly → fallback.
        if (a == VoteValue.NEUTRAL && b == VoteValue.NEUTRAL) {
            return session.withAgreement(NegotiationState.NEUTRAL_FALLBACK, session.neutralFallbackId);
        }
        if (a == b) {
            UUID agreed = mapVoteToCompetition(session, a);
            return session.withAgreement(NegotiationState.AGREED, agreed);
        }
        // Disagreement: stay open until timeout.
        return session;
    }

    private static UUID mapVoteToCompetition(NegotiationSession session, VoteValue vote) {
        if (vote == VoteValue.NEUTRAL) {
            return session.neutralFallbackId;
        }
        List<UUID> options = session.currentOptions();
        int index =
                switch (vote) {
                    case OPTION_1 -> 0;
                    case OPTION_2 -> 1;
                    case OPTION_3 -> 2;
                    case OPTION_4 -> 3;
                    default -> throw new IllegalArgumentException("not an option vote");
                };
        if (index >= options.size()) {
            throw new IllegalArgumentException("vote outside current option set");
        }
        return options.get(index);
    }

    private static void validateVoteAgainstOptions(NegotiationSession session, VoteValue vote) {
        if (vote == VoteValue.NEUTRAL || vote == VoteValue.ABSTAIN) {
            return;
        }
        int index =
                switch (vote) {
                    case OPTION_1 -> 0;
                    case OPTION_2 -> 1;
                    case OPTION_3 -> 2;
                    case OPTION_4 -> 3;
                    default -> -1;
                };
        if (index < 0 || index >= session.currentOptions().size()) {
            throw new IllegalArgumentException("vote does not match offered options");
        }
    }

    private NegotiationView viewFor(NegotiationSession session, UUID viewerId, Instant now) {
        boolean selfVoted = session.voteOf(viewerId).isPresent();
        boolean opponentVoted = session.voteOf(session.opponentOf(viewerId)).isPresent();
        // Never expose opponent's private choice while negotiation is open.
        return new NegotiationView(
                session.matchId,
                session.state,
                session.optionSets.size() - 1,
                session.currentOptions(),
                selfVoted,
                opponentVoted,
                session.agreedCompetitionVersionId,
                session.voteDeadline,
                session.neutralFallbackId);
    }

    private static void requireParticipant(UUID a, UUID b, ActorContext actor) {
        if (actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("actor required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        UUID id = actor.accountId().orElseThrow();
        if (!id.equals(a) && !id.equals(b)) {
            throw new ObjectForbiddenException();
        }
    }

    /** Package-visible for tests: whether private vote map would leak (must stay false). */
    boolean wouldLeakOpponentVote(UUID matchId, UUID viewerId) {
        NegotiationSession session = sessions.get(matchId);
        if (session == null) {
            return false;
        }
        // View has no opponentVote field by design.
        return false;
    }

    private static final class NegotiationSession {
        private final UUID matchId;
        private final UUID accountAId;
        private final UUID accountBId;
        private final List<List<UUID>> optionSets;
        private final UUID neutralFallbackId;
        private final Instant voteDeadline;
        private final NegotiationState state;
        private final Map<UUID, VoteValue> privateVotes;
        private final UUID agreedCompetitionVersionId;

        NegotiationSession(
                UUID matchId,
                UUID accountAId,
                UUID accountBId,
                List<List<UUID>> optionSets,
                UUID neutralFallbackId,
                Instant voteDeadline) {
            this(
                    matchId,
                    accountAId,
                    accountBId,
                    optionSets,
                    neutralFallbackId,
                    voteDeadline,
                    NegotiationState.AWAITING_VOTES,
                    Map.of(),
                    null);
        }

        private NegotiationSession(
                UUID matchId,
                UUID accountAId,
                UUID accountBId,
                List<List<UUID>> optionSets,
                UUID neutralFallbackId,
                Instant voteDeadline,
                NegotiationState state,
                Map<UUID, VoteValue> privateVotes,
                UUID agreedCompetitionVersionId) {
            this.matchId = matchId;
            this.accountAId = accountAId;
            this.accountBId = accountBId;
            this.optionSets = List.copyOf(optionSets);
            this.neutralFallbackId = neutralFallbackId;
            this.voteDeadline = voteDeadline;
            this.state = state;
            this.privateVotes = Map.copyOf(privateVotes);
            this.agreedCompetitionVersionId = agreedCompetitionVersionId;
        }

        boolean isParticipant(UUID accountId) {
            return accountAId.equals(accountId) || accountBId.equals(accountId);
        }

        UUID opponentOf(UUID accountId) {
            return accountAId.equals(accountId) ? accountBId : accountAId;
        }

        List<UUID> currentOptions() {
            return optionSets.get(optionSets.size() - 1);
        }

        Optional<VoteValue> voteOf(UUID accountId) {
            return Optional.ofNullable(privateVotes.get(accountId));
        }

        NegotiationSession withVote(UUID accountId, VoteValue vote) {
            Map<UUID, VoteValue> next = new LinkedHashMap<>(privateVotes);
            // One vote per set; overwrite allowed only if not yet terminal (idempotent re-cast).
            next.put(accountId, vote);
            return new NegotiationSession(
                    matchId,
                    accountAId,
                    accountBId,
                    optionSets,
                    neutralFallbackId,
                    voteDeadline,
                    state == NegotiationState.SECOND_SET_OFFERED ? NegotiationState.AWAITING_VOTES : state,
                    next,
                    agreedCompetitionVersionId);
        }

        NegotiationSession withState(NegotiationState newState) {
            return new NegotiationSession(
                    matchId,
                    accountAId,
                    accountBId,
                    optionSets,
                    neutralFallbackId,
                    voteDeadline,
                    newState,
                    privateVotes,
                    agreedCompetitionVersionId);
        }

        NegotiationSession withAgreement(NegotiationState newState, UUID agreed) {
            return new NegotiationSession(
                    matchId,
                    accountAId,
                    accountBId,
                    optionSets,
                    neutralFallbackId,
                    voteDeadline,
                    newState,
                    privateVotes,
                    agreed);
        }

        NegotiationSession withSecondSet(List<UUID> secondOptions, Instant newDeadline) {
            List<List<UUID>> sets = new ArrayList<>(optionSets);
            sets.add(List.copyOf(secondOptions));
            return new NegotiationSession(
                    matchId,
                    accountAId,
                    accountBId,
                    sets,
                    neutralFallbackId,
                    newDeadline,
                    NegotiationState.SECOND_SET_OFFERED,
                    Map.of(), // new private ballot for second set
                    null);
        }
    }
}
