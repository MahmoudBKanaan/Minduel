package com.minduel.battle.domain;

import com.minduel.battle.domain.BattleCommand.AnswerCompleted;
import com.minduel.battle.domain.BattleCommand.AnswerStarted;
import com.minduel.battle.domain.BattleCommand.CastCompetitionVote;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleCommand.DiscussionReady;
import com.minduel.battle.domain.BattleCommand.Heartbeat;
import com.minduel.battle.domain.BattleCommand.LeaveBattle;
import com.minduel.battle.domain.BattleCommand.NextRoundReady;
import com.minduel.battle.domain.BattleCommand.SubmitFairnessResponse;
import com.minduel.battle.domain.BattleCommand.SubmitPeerScore;
import com.minduel.battle.domain.BattleEvent.AnswerTurnCompleted;
import com.minduel.battle.domain.BattleEvent.AnswerTurnStarted;
import com.minduel.battle.domain.BattleEvent.BattleCreated;
import com.minduel.battle.domain.BattleEvent.BattleFinalised;
import com.minduel.battle.domain.BattleEvent.BattleTerminated;
import com.minduel.battle.domain.BattleEvent.CompetitionSelected;
import com.minduel.battle.domain.BattleEvent.ControlConnected;
import com.minduel.battle.domain.BattleEvent.DiscussionStarted;
import com.minduel.battle.domain.BattleEvent.FairnessRecorded;
import com.minduel.battle.domain.BattleEvent.MediaConnected;
import com.minduel.battle.domain.BattleEvent.ParticipantLeft;
import com.minduel.battle.domain.BattleEvent.PeerScoreLocked;
import com.minduel.battle.domain.BattleEvent.ReadinessRecorded;
import com.minduel.battle.domain.BattleEvent.RecoveryCleared;
import com.minduel.battle.domain.BattleEvent.RecoveryEntered;
import com.minduel.battle.domain.BattleEvent.RoundCompleted;
import com.minduel.battle.domain.BattleEvent.RoundStarted;
import com.minduel.battle.domain.BattleEvent.RoundsPrepared;
import com.minduel.battle.domain.BattleEvent.ScoresRevealed;
import com.minduel.battle.domain.BattleInvariant.InvariantViolationException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * In-memory authoritative battle aggregate (KB §14 / D-017).
 *
 * <p>Holds state, participants, current round, timers, locked scores and completion. Exposes one
 * method per {@link BattleCommand} (and bootstrap factory methods) that validates invariants and
 * emits {@link BattleEvent}s.
 */
public final class BattleAggregate {
    public static final String EVENT_SCHEMA = "1.0";
    public static final Duration DEFAULT_ANSWER_TIMER = Duration.ofSeconds(90);
    /** Discussion soft timer (KB §14.2). */
    public static final Duration DEFAULT_DISCUSSION_SOFT = Duration.ofSeconds(60);
    /** Mutual discussion extension cap (KB §14.2). */
    public static final Duration DEFAULT_DISCUSSION_MAX = Duration.ofSeconds(180);
    /** Next-round readiness timer (KB §14.2 / BR-046). */
    public static final Duration DEFAULT_READINESS_TIMER = Duration.ofSeconds(60);

    private final UUID battleId;
    private final UUID matchReservationId;
    private final String language;
    private UUID competitionVersionId;
    private BattleState state;
    private int currentRound;
    private long sequence;
    private long version;
    private final String battleRuleVersion;
    private final String scoringRuleVersion;
    private final String progressionRuleVersion;
    private final Instant createdAt;
    private Instant startedAt;
    private Instant completedAt;
    private String terminationReason;

    private final List<BattleParticipant> participants = new ArrayList<>();
    private final List<UUID> questionVersionIds = new ArrayList<>();
    private RoundRuntime currentRoundRuntime;
    private BattleState stateBeforeRecovery;
    private final List<BattleEvent> pendingEvents = new ArrayList<>();
    private final Set<UUID> processedClientCommandIds = new HashSet<>();
    private final Set<UUID> controlReadyAccountIds = new HashSet<>();
    private final Set<UUID> mediaReadyAccountIds = new HashSet<>();

    private BattleAggregate(
            UUID battleId,
            UUID matchReservationId,
            String language,
            UUID competitionVersionId,
            BattleState state,
            String battleRuleVersion,
            String scoringRuleVersion,
            String progressionRuleVersion,
            Instant createdAt) {
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.matchReservationId = Objects.requireNonNull(matchReservationId, "matchReservationId");
        this.language = Objects.requireNonNull(language, "language");
        this.competitionVersionId = competitionVersionId;
        this.state = Objects.requireNonNull(state, "state");
        this.battleRuleVersion = battleRuleVersion;
        this.scoringRuleVersion = scoringRuleVersion;
        this.progressionRuleVersion = progressionRuleVersion;
        this.createdAt = createdAt;
        this.currentRound = 0;
        this.sequence = 0;
        this.version = 0;
    }

    public static BattleAggregate createFromAcceptedMatch(
            UUID battleId,
            UUID matchReservationId,
            String language,
            UUID competitionVersionId,
            UUID accountAId,
            String aliasA,
            UUID avatarA,
            UUID accountBId,
            String aliasB,
            UUID avatarB,
            String battleRuleVersion,
            String scoringRuleVersion,
            String progressionRuleVersion,
            Instant now,
            UUID correlationId) {
        BattleAggregate agg = new BattleAggregate(
                battleId,
                matchReservationId,
                language,
                competitionVersionId,
                BattleState.RESERVED,
                battleRuleVersion,
                scoringRuleVersion,
                progressionRuleVersion,
                now);
        Instant joined = now;
        agg.participants.add(new BattleParticipant(
                UUID.randomUUID(), battleId, accountAId, "A", aliasA, avatarA, false, joined, null));
        agg.participants.add(new BattleParticipant(
                UUID.randomUUID(), battleId, accountBId, "B", aliasB, avatarB, false, joined, null));
        BattleInvariant.requireExactlyTwoParticipants(agg.participants);
        agg.emit(new BattleCreated(
                EVENT_SCHEMA,
                UUID.randomUUID(),
                battleId,
                agg.nextSequence(),
                now,
                correlationId,
                matchReservationId,
                language,
                competitionVersionId,
                accountAId,
                accountBId));
        return agg;
    }

    public List<BattleEvent> pullEvents() {
        List<BattleEvent> copy = List.copyOf(pendingEvents);
        pendingEvents.clear();
        return copy;
    }

    public UUID battleId() {
        return battleId;
    }

    public BattleState state() {
        return state;
    }

    public long sequence() {
        return sequence;
    }

    public long version() {
        return version;
    }

    /** Aligns the in-memory token with the version committed by the durable optimistic writer. */
    public void alignDurableVersion(long durableVersion) {
        if (durableVersion < 0) {
            throw new IllegalArgumentException("durableVersion must be non-negative");
        }
        this.version = durableVersion;
    }

    public int currentRound() {
        return currentRound;
    }

    public List<BattleParticipant> participants() {
        return List.copyOf(participants);
    }

    public Optional<RoundRuntime> currentRoundRuntime() {
        return Optional.ofNullable(currentRoundRuntime);
    }

    public UUID competitionVersionId() {
        return competitionVersionId;
    }

    public String language() {
        return language;
    }

    public UUID matchReservationId() {
        return matchReservationId;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Instant completedAt() {
        return completedAt;
    }

    public String terminationReason() {
        return terminationReason;
    }

    public List<UUID> questionVersionIds() {
        return List.copyOf(questionVersionIds);
    }

    public Battle toBattleSnapshot() {
        return new Battle(
                battleId,
                matchReservationId,
                language,
                competitionVersionId,
                state.name(),
                currentRound,
                sequence,
                version,
                battleRuleVersion,
                scoringRuleVersion,
                progressionRuleVersion,
                createdAt,
                startedAt,
                completedAt,
                terminationReason);
    }

    /** Complete durable snapshot used to rehydrate an active aggregate after process restart. */
    public PersistedState persistedState() {
        RoundRuntimeState round = currentRoundRuntime == null
                ? null
                : new RoundRuntimeState(
                        currentRoundRuntime.roundNumber,
                        currentRoundRuntime.questionVersionId,
                        currentRoundRuntime.firstSpeaker.name(),
                        currentRoundRuntime.roundState.name(),
                        currentRoundRuntime.answerDeadline,
                        currentRoundRuntime.discussionStartedAt,
                        currentRoundRuntime.discussionDeadline,
                        currentRoundRuntime.readinessDeadline,
                        currentRoundRuntime.lockedScores,
                        currentRoundRuntime.fairnessRespondents,
                        currentRoundRuntime.readiness,
                        currentRoundRuntime.discussionExtensionRequests);
        return new PersistedState(
                toBattleSnapshot(),
                participants,
                questionVersionIds,
                round,
                stateBeforeRecovery == null ? null : stateBeforeRecovery.name(),
                processedClientCommandIds,
                controlReadyAccountIds,
                mediaReadyAccountIds);
    }

    /** Rehydrates exactly the state emitted by {@link #persistedState()}. */
    public static BattleAggregate rehydrate(PersistedState persisted) {
        Objects.requireNonNull(persisted, "persisted");
        Battle snapshot = persisted.battle();
        BattleAggregate aggregate = new BattleAggregate(
                snapshot.id(),
                snapshot.matchReservationId(),
                snapshot.language(),
                snapshot.competitionVersionId(),
                BattleState.parse(snapshot.state()),
                snapshot.battleRuleVersion(),
                snapshot.scoringRuleVersion(),
                snapshot.progressionRuleVersion(),
                snapshot.createdAt());
        aggregate.currentRound = snapshot.currentRound();
        aggregate.sequence = snapshot.sequence();
        aggregate.version = snapshot.version();
        aggregate.startedAt = snapshot.startedAt();
        aggregate.completedAt = snapshot.completedAt();
        aggregate.terminationReason = snapshot.terminationReason();
        aggregate.participants.addAll(persisted.participants());
        aggregate.questionVersionIds.addAll(persisted.questionVersionIds());
        aggregate.processedClientCommandIds.addAll(persisted.processedClientCommandIds());
        aggregate.controlReadyAccountIds.addAll(persisted.controlReadyAccountIds());
        aggregate.mediaReadyAccountIds.addAll(persisted.mediaReadyAccountIds());
        aggregate.stateBeforeRecovery =
                persisted.stateBeforeRecovery() == null ? null : BattleState.parse(persisted.stateBeforeRecovery());
        if (persisted.currentRound() != null) {
            RoundRuntimeState state = persisted.currentRound();
            RoundRuntime round = new RoundRuntime(
                    state.roundNumber(), state.questionVersionId(), ParticipantSeat.parse(state.firstSpeaker()));
            round.roundState = RoundState.valueOf(state.roundState());
            round.answerDeadline = state.answerDeadline();
            round.discussionStartedAt = state.discussionStartedAt();
            round.discussionDeadline = state.discussionDeadline();
            round.readinessDeadline = state.readinessDeadline();
            round.lockedScores.putAll(state.lockedScores());
            round.fairnessRespondents.addAll(state.fairnessRespondents());
            round.readiness.addAll(state.readiness());
            round.discussionExtensionRequests.addAll(state.discussionExtensionRequests());
            aggregate.currentRoundRuntime = round;
        }
        return aggregate;
    }

    public record PersistedState(
            Battle battle,
            List<BattleParticipant> participants,
            List<UUID> questionVersionIds,
            RoundRuntimeState currentRound,
            String stateBeforeRecovery,
            Set<UUID> processedClientCommandIds,
            Set<UUID> controlReadyAccountIds,
            Set<UUID> mediaReadyAccountIds) {
        public PersistedState {
            Objects.requireNonNull(battle, "battle");
            participants = List.copyOf(participants);
            questionVersionIds = List.copyOf(questionVersionIds);
            processedClientCommandIds = Set.copyOf(processedClientCommandIds);
            controlReadyAccountIds = controlReadyAccountIds == null ? Set.of() : Set.copyOf(controlReadyAccountIds);
            mediaReadyAccountIds = mediaReadyAccountIds == null ? Set.of() : Set.copyOf(mediaReadyAccountIds);
        }
    }

    public record RoundRuntimeState(
            int roundNumber,
            UUID questionVersionId,
            String firstSpeaker,
            String roundState,
            Instant answerDeadline,
            Instant discussionStartedAt,
            Instant discussionDeadline,
            Instant readinessDeadline,
            Map<UUID, Integer> lockedScores,
            Set<UUID> fairnessRespondents,
            Set<UUID> readiness,
            Set<UUID> discussionExtensionRequests) {
        public RoundRuntimeState {
            lockedScores = Map.copyOf(lockedScores);
            fairnessRespondents = Set.copyOf(fairnessRespondents);
            readiness = Set.copyOf(readiness);
            discussionExtensionRequests = Set.copyOf(discussionExtensionRequests);
        }
    }

    // --- Commands ---

    public void connectControl(ConnectControl command) {
        applyIdempotent(command, () -> {
            BattleInvariant.requireNotFinalised(state);
            requireParticipant(command.actorAccountId());
            markConnected(command.actorAccountId(), true);
            controlReadyAccountIds.add(command.actorAccountId());
            if (state == BattleState.RESERVED
                    || state == BattleState.RECOVERING && stateBeforeRecovery == BattleState.RESERVED) {
                transition(BattleState.CONNECTING_CONTROL, command.receivedAt());
            }
            emit(new ControlConnected(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.actorAccountId()));
        });
    }

    public void connectMedia(ConnectMedia command) {
        applyIdempotent(command, () -> {
            BattleInvariant.requireNotFinalised(state);
            requireParticipant(command.actorAccountId());
            if (!controlReadyAccountIds.contains(command.actorAccountId())) {
                throw new IllegalStateException("media cannot become ready before control");
            }
            mediaReadyAccountIds.add(command.actorAccountId());
            if (state == BattleState.CONNECTING_CONTROL
                    || state == BattleState.CONNECTING_MEDIA
                    || state == BattleState.RECOVERING) {
                if (state != BattleState.CONNECTING_MEDIA && state != BattleState.RECOVERING) {
                    transition(BattleState.CONNECTING_MEDIA, command.receivedAt());
                }
            }
            emit(new MediaConnected(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.actorAccountId()));
            if (competitionVersionId != null && bothParticipantsFullyReady() && state == BattleState.CONNECTING_MEDIA) {
                transition(BattleState.PREPARING_ROUNDS, command.receivedAt());
            } else if (competitionVersionId == null
                    && bothParticipantsFullyReady()
                    && state == BattleState.CONNECTING_MEDIA) {
                transition(BattleState.NEGOTIATING_COMPETITION, command.receivedAt());
            }
        });
    }

    /** Removes server-confirmed media presence; participant control state remains authoritative. */
    public void disconnectMedia(UUID accountId, Instant now, UUID correlationId) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(correlationId, "correlationId");
        BattleInvariant.requireNotFinalised(state);
        requireParticipant(accountId);
        if (!mediaReadyAccountIds.remove(accountId)) {
            return;
        }
        if (state == BattleState.NEGOTIATING_COMPETITION
                || state == BattleState.PREPARING_ROUNDS
                || state == BattleState.ACTIVE) {
            enterRecovery(now, correlationId);
        }
    }

    /**
     * Enters competition negotiation for random-mode battles (no competition fixed yet). No-op if
     * already negotiating or competition is already selected.
     */
    public void beginCompetitionNegotiation(Instant now, UUID correlationId) {
        BattleInvariant.requireNotFinalised(state);
        if (competitionVersionId != null) {
            if (state == BattleState.CONNECTING_MEDIA || state == BattleState.CONNECTING_CONTROL) {
                transition(BattleState.PREPARING_ROUNDS, now);
            }
            return;
        }
        if (state == BattleState.NEGOTIATING_COMPETITION) {
            return;
        }
        if (state != BattleState.CONNECTING_MEDIA && state != BattleState.CONNECTING_CONTROL) {
            throw new IllegalStateException("cannot begin negotiation in " + state);
        }
        transition(BattleState.NEGOTIATING_COMPETITION, now);
    }

    public void castCompetitionVote(CastCompetitionVote command) {
        applyIdempotent(command, () -> {
            BattleInvariant.requireNotFinalised(state);
            requireParticipant(command.actorAccountId());
            if (state != BattleState.NEGOTIATING_COMPETITION && state != BattleState.CONNECTING_MEDIA) {
                throw new IllegalStateException("competition vote not allowed in " + state);
            }
            this.competitionVersionId = command.competitionVersionId();
            if (state != BattleState.NEGOTIATING_COMPETITION) {
                transition(BattleState.NEGOTIATING_COMPETITION, command.receivedAt());
            }
            emit(new CompetitionSelected(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.competitionVersionId()));
            transition(BattleState.PREPARING_ROUNDS, command.receivedAt());
        });
    }

    public void prepareRounds(List<UUID> tenQuestionVersionIds, Instant now, UUID correlationId) {
        Objects.requireNonNull(tenQuestionVersionIds, "tenQuestionVersionIds");
        if (tenQuestionVersionIds.size() != 10) {
            throw new IllegalArgumentException("exactly ten question versions required");
        }
        if (state != BattleState.PREPARING_ROUNDS && state != BattleState.NEGOTIATING_COMPETITION) {
            throw new IllegalStateException("cannot prepare rounds in " + state);
        }
        if (competitionVersionId == null) {
            throw new IllegalStateException("competition required before preparing rounds");
        }
        questionVersionIds.clear();
        questionVersionIds.addAll(tenQuestionVersionIds);
        if (state != BattleState.PREPARING_ROUNDS) {
            transition(BattleState.PREPARING_ROUNDS, now);
        }
        emit(new RoundsPrepared(EVENT_SCHEMA, UUID.randomUUID(), battleId, nextSequence(), now, correlationId, 10));
        transition(BattleState.ACTIVE, now);
        this.startedAt = now;
        startRound(1, now, correlationId);
    }

    public void answerStarted(AnswerStarted command) {
        applyIdempotent(command, () -> {
            requireActivePlay();
            BattleInvariant.requireExpectedSequence(sequence, command.expectedSequence());
            RoundRuntime round = requireRound(command.roundNumber());
            ParticipantSeat seat = seatOf(command.actorAccountId());
            boolean first =
                    round.roundState == RoundState.QUESTION_PRESENTED || round.roundState == RoundState.FIRST_ANSWER;
            BattleInvariant.requireLegalSpeaker(command.roundNumber(), seat, first);
            if (round.roundState == RoundState.QUESTION_PRESENTED) {
                round.roundState = RoundState.FIRST_ANSWER;
            } else if (round.roundState == RoundState.FIRST_SCORE) {
                round.roundState = RoundState.SECOND_ANSWER;
            }
            round.answerDeadline = command.receivedAt().plus(DEFAULT_ANSWER_TIMER);
            emit(new AnswerTurnStarted(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.roundNumber(),
                    seat,
                    round.answerDeadline));
        });
    }

    public void answerCompleted(AnswerCompleted command) {
        applyIdempotent(command, () -> {
            requireActivePlay();
            RoundRuntime round = requireRound(command.roundNumber());
            ParticipantSeat seat = seatOf(command.actorAccountId());
            boolean firstPhase = round.roundState == RoundState.FIRST_ANSWER;
            BattleInvariant.requireLegalSpeaker(command.roundNumber(), seat, firstPhase);
            if (firstPhase) {
                round.roundState = RoundState.FIRST_SCORE;
            } else if (round.roundState == RoundState.SECOND_ANSWER) {
                round.roundState = RoundState.SECOND_SCORE;
            } else {
                throw new IllegalStateException("answer complete illegal in " + round.roundState);
            }
            emit(new AnswerTurnCompleted(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.roundNumber(),
                    seat));
        });
    }

    public void submitPeerScore(SubmitPeerScore command) {
        applyIdempotent(command, () -> {
            requireActivePlay();
            RoundRuntime round = requireRound(command.roundNumber());
            ParticipantSeat scorer = seatOf(command.actorAccountId());
            boolean firstScore = round.roundState == RoundState.FIRST_SCORE;
            if (!firstScore && round.roundState != RoundState.SECOND_SCORE) {
                throw new IllegalStateException("scoring not open");
            }
            BattleInvariant.requireLegalListener(command.roundNumber(), scorer, firstScore);
            UUID expectedScored = accountOf(scorer.opponent());
            if (!expectedScored.equals(command.scoredAccountId())) {
                throw new IllegalArgumentException("scored account is not the current speaker");
            }
            if (round.lockedScores.containsKey(command.actorAccountId())) {
                throw new IllegalStateException("score already locked");
            }
            round.lockedScores.put(command.actorAccountId(), command.score());
            emit(new PeerScoreLocked(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.roundNumber(),
                    command.actorAccountId(),
                    command.scoredAccountId()));
            if (round.lockedScores.size() == 2) {
                round.roundState = RoundState.SCORES_LOCKED;
                BattleInvariant.requireNoEarlyReveal(2, true);
                int scoreA = scoreForSeat(round, ParticipantSeat.A);
                int scoreB = scoreForSeat(round, ParticipantSeat.B);
                round.roundState = RoundState.SCORES_REVEALED;
                emit(new ScoresRevealed(
                        EVENT_SCHEMA,
                        UUID.randomUUID(),
                        battleId,
                        nextSequence(),
                        command.receivedAt(),
                        command.clientCommandId(),
                        command.roundNumber(),
                        scoreA,
                        scoreB));
                round.roundState = RoundState.FAIRNESS;
            }
        });
    }

    public void submitFairnessResponse(SubmitFairnessResponse command) {
        applyIdempotent(command, () -> {
            requireActivePlay();
            RoundRuntime round = requireRound(command.roundNumber());
            if (round.roundState != RoundState.FAIRNESS) {
                throw new IllegalStateException("fairness not open");
            }
            BattleInvariant.requireOneFairnessResponse(round.fairnessRespondents, command.actorAccountId());
            round.fairnessRespondents.add(command.actorAccountId());
            emit(new FairnessRecorded(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.roundNumber(),
                    command.actorAccountId(),
                    command.verdict()));
            if (round.fairnessRespondents.size() == 2) {
                round.roundState = RoundState.DISCUSSION;
                round.discussionStartedAt = command.receivedAt();
                round.discussionDeadline = command.receivedAt().plus(DEFAULT_DISCUSSION_SOFT);
                emit(new DiscussionStarted(
                        EVENT_SCHEMA,
                        UUID.randomUUID(),
                        battleId,
                        nextSequence(),
                        command.receivedAt(),
                        command.clientCommandId(),
                        command.roundNumber()));
            }
        });
    }

    public void discussionReady(DiscussionReady command) {
        applyIdempotent(command, () -> {
            requireActivePlay();
            RoundRuntime round = requireRound(command.roundNumber());
            if (round.roundState != RoundState.DISCUSSION && round.roundState != RoundState.READINESS) {
                throw new IllegalStateException("discussion not open");
            }
            if (round.discussionStartedAt == null) {
                round.discussionStartedAt = command.receivedAt();
                round.discussionDeadline = command.receivedAt().plus(DEFAULT_DISCUSSION_SOFT);
            }
            round.roundState = RoundState.READINESS;
            round.readiness.add(command.actorAccountId());
            if (round.readinessDeadline == null) {
                round.readinessDeadline = command.receivedAt().plus(DEFAULT_READINESS_TIMER);
            }
            emit(new ReadinessRecorded(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.roundNumber(),
                    command.actorAccountId()));
        });
    }

    /**
     * Records a mutual discussion extension request. When both participants have requested,
     * extends the discussion deadline up to {@link #DEFAULT_DISCUSSION_MAX} from discussion start
     * (KB §14.2).
     *
     * @return current discussion deadline after applying any mutual extension
     */
    public Instant requestDiscussionExtension(int roundNumber, UUID accountId, Instant now) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(now, "now");
        requireActivePlay();
        requireParticipant(accountId);
        RoundRuntime round = requireRound(roundNumber);
        if (round.roundState != RoundState.DISCUSSION && round.roundState != RoundState.READINESS) {
            throw new IllegalStateException("discussion extension not open");
        }
        if (round.discussionStartedAt == null) {
            round.discussionStartedAt = now;
            round.discussionDeadline = now.plus(DEFAULT_DISCUSSION_SOFT);
        }
        round.discussionExtensionRequests.add(accountId);
        if (round.discussionExtensionRequests.size() >= 2) {
            Instant maxDeadline = round.discussionStartedAt.plus(DEFAULT_DISCUSSION_MAX);
            if (round.discussionDeadline == null || round.discussionDeadline.isBefore(maxDeadline)) {
                round.discussionDeadline = maxDeadline;
            }
        }
        return round.discussionDeadline;
    }

    public void nextRoundReady(NextRoundReady command) {
        applyIdempotent(command, () -> {
            requireActivePlay();
            RoundRuntime round = requireRound(command.completedRoundNumber());
            if (round.roundState != RoundState.READINESS && round.roundState != RoundState.DISCUSSION) {
                throw new IllegalStateException("readiness not open");
            }
            if (round.roundState == RoundState.DISCUSSION) {
                round.roundState = RoundState.READINESS;
            }
            if (round.readinessDeadline == null) {
                round.readinessDeadline = command.receivedAt().plus(DEFAULT_READINESS_TIMER);
            }
            round.readiness.add(command.actorAccountId());
            emit(new ReadinessRecorded(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.completedRoundNumber(),
                    command.actorAccountId()));
            if (round.readiness.size() >= 2) {
                completeRound(command.completedRoundNumber(), command.receivedAt(), command.clientCommandId());
            }
        });
    }

    /**
     * Advances after readiness timeout (BR-046). Never creates a strike — reminders/unresponsive
     * handling are orchestration concerns outside this method.
     */
    public void resolveReadinessTimeout(int completedRoundNumber, Instant now, UUID correlationId) {
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(correlationId, "correlationId");
        requireActivePlay();
        RoundRuntime round = requireRound(completedRoundNumber);
        if (round.roundState != RoundState.READINESS && round.roundState != RoundState.DISCUSSION) {
            throw new IllegalStateException("readiness timeout not allowed in " + round.roundState);
        }
        completeRound(completedRoundNumber, now, correlationId);
    }

    public void leaveBattle(LeaveBattle command) {
        applyIdempotent(command, () -> {
            BattleInvariant.requireNotFinalised(state);
            requireParticipant(command.actorAccountId());
            markLeft(command.actorAccountId(), command.receivedAt());
            controlReadyAccountIds.remove(command.actorAccountId());
            mediaReadyAccountIds.remove(command.actorAccountId());
            emit(new ParticipantLeft(
                    EVENT_SCHEMA,
                    UUID.randomUUID(),
                    battleId,
                    nextSequence(),
                    command.receivedAt(),
                    command.clientCommandId(),
                    command.actorAccountId(),
                    command.reason()));
            String reasonCode =
                    switch (command.reason()) {
                        case USER_LEFT -> "FORFEIT_USER_LEFT";
                        case SAFETY -> "TERMINATED_SAFETY";
                        case UNRESPONSIVE -> "FORFEIT_UNRESPONSIVE";
                        case MEDIA_FAILURE -> "TERMINATED_MEDIA_FAILURE";
                    };
            terminate(reasonCode, command.receivedAt(), command.clientCommandId());
        });
    }

    public void heartbeat(Heartbeat command) {
        applyIdempotent(command, () -> {
            requireParticipant(command.actorAccountId());
            // Heartbeat does not advance protocol; optional recovery clear.
            if (state == BattleState.RECOVERING && bothParticipantsFullyReady()) {
                BattleState resume = stateBeforeRecovery == null ? BattleState.ACTIVE : stateBeforeRecovery;
                transition(resume, command.receivedAt());
                emit(new RecoveryCleared(
                        EVENT_SCHEMA,
                        UUID.randomUUID(),
                        battleId,
                        nextSequence(),
                        command.receivedAt(),
                        command.clientCommandId(),
                        resume));
            }
        });
    }

    public void enterRecovery(Instant now, UUID correlationId) {
        BattleInvariant.requireNotFinalised(state);
        if (state == BattleState.RECOVERING) {
            return;
        }
        stateBeforeRecovery = state;
        transition(BattleState.RECOVERING, now);
        emit(new RecoveryEntered(EVENT_SCHEMA, UUID.randomUUID(), battleId, nextSequence(), now, correlationId));
    }

    public void finalise(Instant now, UUID correlationId) {
        BattleInvariant.requireNotFinalised(state);
        transition(BattleState.FINALISING, now);
        transition(BattleState.COMPLETED, now);
        this.completedAt = now;
        emit(new BattleFinalised(EVENT_SCHEMA, UUID.randomUUID(), battleId, nextSequence(), now, correlationId));
    }

    // --- internals ---

    private void completeRound(int roundNumber, Instant now, UUID correlationId) {
        RoundRuntime round = requireRound(roundNumber);
        round.roundState = RoundState.COMPLETED;
        emit(new RoundCompleted(
                EVENT_SCHEMA, UUID.randomUUID(), battleId, nextSequence(), now, correlationId, roundNumber));
        if (roundNumber >= 10) {
            finalise(now, correlationId);
        } else {
            startRound(roundNumber + 1, now, correlationId);
        }
    }

    private void startRound(int roundNumber, Instant now, UUID correlationId) {
        if (roundNumber < 1 || roundNumber > 10) {
            throw new IllegalArgumentException("roundNumber out of range");
        }
        UUID questionVersionId = questionVersionIds.get(roundNumber - 1);
        ParticipantSeat first = ParticipantSeat.firstSpeakerForRound(roundNumber);
        currentRound = roundNumber;
        currentRoundRuntime = new RoundRuntime(roundNumber, questionVersionId, first);
        BattleInvariant.requireAtMostOneActiveRound(List.of(currentRoundRuntime.toBattleRound(battleId, now)));
        emit(new RoundStarted(
                EVENT_SCHEMA,
                UUID.randomUUID(),
                battleId,
                nextSequence(),
                now,
                correlationId,
                roundNumber,
                questionVersionId,
                first));
    }

    private void terminate(String reason, Instant now, UUID correlationId) {
        if (state.isTerminal()) {
            return;
        }
        transition(BattleState.TERMINATED, now);
        this.completedAt = now;
        this.terminationReason = reason;
        emit(new BattleTerminated(
                EVENT_SCHEMA, UUID.randomUUID(), battleId, nextSequence(), now, correlationId, reason));
    }

    private void transition(BattleState next, Instant now) {
        if (!state.canTransitionTo(next) && state != next) {
            // Allow explicit terminal from leave
            if (!(next == BattleState.TERMINATED || next == BattleState.COMPLETED)) {
                throw new IllegalStateException("illegal transition " + state + " -> " + next);
            }
        }
        this.state = next;
        this.version++;
    }

    private void applyIdempotent(BattleCommand command, Runnable body) {
        Objects.requireNonNull(command, "command");
        if (!command.battleId().equals(battleId)) {
            throw new IllegalArgumentException("battle id mismatch");
        }
        if (!processedClientCommandIds.add(command.clientCommandId())) {
            return; // duplicate command — no-op
        }
        body.run();
    }

    private void emit(BattleEvent event) {
        pendingEvents.add(event);
        this.sequence = event.sequence();
    }

    private long nextSequence() {
        return sequence + 1;
    }

    private void requireActivePlay() {
        if (!state.allowsRoundPlay()) {
            throw new IllegalStateException("battle not active for round play: " + state);
        }
    }

    private RoundRuntime requireRound(int roundNumber) {
        if (currentRoundRuntime == null || currentRoundRuntime.roundNumber != roundNumber) {
            throw new IllegalStateException("round not current");
        }
        return currentRoundRuntime;
    }

    private BattleParticipant requireParticipant(UUID accountId) {
        return participants.stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("not a participant"));
    }

    private ParticipantSeat seatOf(UUID accountId) {
        return ParticipantSeat.parse(requireParticipant(accountId).seat());
    }

    private UUID accountOf(ParticipantSeat seat) {
        return BattleInvariant.findSeat(participants, seat)
                .orElseThrow(() ->
                        new InvariantViolationException(BattleInvariant.Violation.MISSING_SEAT_A_OR_B, "seat missing"))
                .accountId();
    }

    private void markConnected(UUID accountId, boolean connected) {
        for (int i = 0; i < participants.size(); i++) {
            BattleParticipant p = participants.get(i);
            if (p.accountId().equals(accountId)) {
                participants.set(
                        i,
                        new BattleParticipant(
                                p.id(),
                                p.battleId(),
                                p.accountId(),
                                p.seat(),
                                p.publicAliasSnapshot(),
                                p.avatarSnapshot(),
                                connected,
                                p.joinedAt(),
                                connected ? null : p.leftAt()));
                return;
            }
        }
    }

    private void markLeft(UUID accountId, Instant leftAt) {
        for (int i = 0; i < participants.size(); i++) {
            BattleParticipant p = participants.get(i);
            if (p.accountId().equals(accountId)) {
                participants.set(
                        i,
                        new BattleParticipant(
                                p.id(),
                                p.battleId(),
                                p.accountId(),
                                p.seat(),
                                p.publicAliasSnapshot(),
                                p.avatarSnapshot(),
                                false,
                                p.joinedAt(),
                                leftAt));
                return;
            }
        }
    }

    public boolean isControlReady(UUID accountId) {
        requireParticipant(accountId);
        return controlReadyAccountIds.contains(accountId);
    }

    public boolean isMediaReady(UUID accountId) {
        requireParticipant(accountId);
        return mediaReadyAccountIds.contains(accountId);
    }

    public boolean bothParticipantsFullyReady() {
        Set<UUID> active = participants.stream()
                .filter(p -> p.leftAt() == null)
                .map(BattleParticipant::accountId)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        return active.size() == 2
                && controlReadyAccountIds.containsAll(active)
                && mediaReadyAccountIds.containsAll(active);
    }

    /** Score received by {@code seat} is locked under the opponent (scorer) account id. */
    private int scoreForSeat(RoundRuntime round, ParticipantSeat seat) {
        UUID scorer = accountOf(seat.opponent());
        Integer score = round.lockedScores.get(scorer);
        if (score == null) {
            throw new IllegalStateException("missing score for seat " + seat);
        }
        return score;
    }

    /** Mutable per-round runtime held only while the round is active. */
    public static final class RoundRuntime {
        private final int roundNumber;
        private final UUID questionVersionId;
        private final ParticipantSeat firstSpeaker;
        private RoundState roundState = RoundState.QUESTION_PRESENTED;
        private Instant answerDeadline;
        private Instant discussionStartedAt;
        private Instant discussionDeadline;
        private Instant readinessDeadline;
        private final Map<UUID, Integer> lockedScores = new HashMap<>();
        private final Set<UUID> fairnessRespondents = new HashSet<>();
        private final Set<UUID> readiness = new HashSet<>();
        private final Set<UUID> discussionExtensionRequests = new HashSet<>();

        RoundRuntime(int roundNumber, UUID questionVersionId, ParticipantSeat firstSpeaker) {
            this.roundNumber = roundNumber;
            this.questionVersionId = questionVersionId;
            this.firstSpeaker = firstSpeaker;
        }

        public int roundNumber() {
            return roundNumber;
        }

        public RoundState roundState() {
            return roundState;
        }

        public ParticipantSeat firstSpeaker() {
            return firstSpeaker;
        }

        public Map<UUID, Integer> lockedScores() {
            return Map.copyOf(lockedScores);
        }

        public Instant answerDeadline() {
            return answerDeadline;
        }

        public Instant discussionDeadline() {
            return discussionDeadline;
        }

        public Instant readinessDeadline() {
            return readinessDeadline;
        }

        public Set<UUID> readinessAccounts() {
            return Set.copyOf(readiness);
        }

        public Set<UUID> discussionExtensionRequests() {
            return Set.copyOf(discussionExtensionRequests);
        }

        BattleRound toBattleRound(UUID battleId, Instant startedAt) {
            return new BattleRound(
                    UUID.randomUUID(),
                    battleId,
                    roundNumber,
                    questionVersionId,
                    firstSpeaker.name(),
                    mapRoundState(roundState),
                    startedAt,
                    roundState == RoundState.COMPLETED ? startedAt : null,
                    answerDeadline,
                    null,
                    null,
                    discussionDeadline,
                    readinessDeadline);
        }

        private static String mapRoundState(RoundState state) {
            return switch (state) {
                case QUESTION_PRESENTED -> "PENDING";
                case FIRST_ANSWER, SECOND_ANSWER -> "ANSWERING";
                case FIRST_SCORE, SECOND_SCORE, SCORES_LOCKED, SCORES_REVEALED -> "SCORING";
                case FAIRNESS -> "FAIRNESS";
                case DISCUSSION -> "DISCUSSION";
                case READINESS -> "READY";
                case COMPLETED -> "COMPLETED";
            };
        }
    }
}
