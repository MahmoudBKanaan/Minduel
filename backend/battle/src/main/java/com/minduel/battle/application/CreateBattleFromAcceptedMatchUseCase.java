package com.minduel.battle.application;

import com.minduel.battle.domain.Battle;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleEvent;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleParticipantRepository;
import com.minduel.battle.domain.BattleRepository;
import com.minduel.battle.domain.BattleState;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Creates an authoritative battle from an accepted match reservation (KB §8.2 / §14).
 *
 * <p>Materialises battle identity, seats A/B, language, competition (when known), and immutable
 * public alias/avatar snapshots for both participants. Emits {@code BATTLE_CREATED}.
 */
@Service
public class CreateBattleFromAcceptedMatchUseCase {
    public static final String DEFAULT_BATTLE_RULE_VERSION = "battle-rules-v1";
    public static final String DEFAULT_SCORING_RULE_VERSION = "peer-score-v1";
    public static final String DEFAULT_PROGRESSION_RULE_VERSION = "progression-v1";

    private final BattleRepository battles;
    private final BattleParticipantRepository participants;
    private final Clock clock;

    public CreateBattleFromAcceptedMatchUseCase(
            BattleRepository battles, BattleParticipantRepository participants, Clock clock) {
        this.battles = Objects.requireNonNull(battles, "battles");
        this.participants = Objects.requireNonNull(participants, "participants");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record CreateBattleCommand(
            UUID matchReservationId,
            String language,
            UUID competitionVersionId,
            UUID accountAId,
            String publicAliasA,
            UUID avatarAId,
            UUID accountBId,
            String publicAliasB,
            UUID avatarBId,
            String battleRuleVersion,
            String scoringRuleVersion,
            String progressionRuleVersion) {
        public CreateBattleCommand {
            Objects.requireNonNull(matchReservationId, "matchReservationId");
            Objects.requireNonNull(language, "language");
            language = language.strip().toLowerCase(java.util.Locale.ROOT);
            if (!language.equals("en") && !language.equals("ar")) {
                throw new IllegalArgumentException("language must be en or ar");
            }
            Objects.requireNonNull(accountAId, "accountAId");
            Objects.requireNonNull(accountBId, "accountBId");
            if (accountAId.equals(accountBId)) {
                throw new IllegalArgumentException("accounts must differ");
            }
            // Canonical seat assignment: lower UUID string → seat A when not pre-ordered.
            if (accountAId.toString().compareTo(accountBId.toString()) > 0) {
                UUID tmp = accountAId;
                accountAId = accountBId;
                accountBId = tmp;
                String tmpAlias = publicAliasA;
                publicAliasA = publicAliasB;
                publicAliasB = tmpAlias;
                UUID tmpAvatar = avatarAId;
                avatarAId = avatarBId;
                avatarBId = tmpAvatar;
            }
            publicAliasA = requireAlias(publicAliasA, "publicAliasA");
            publicAliasB = requireAlias(publicAliasB, "publicAliasB");
            Objects.requireNonNull(avatarAId, "avatarAId");
            Objects.requireNonNull(avatarBId, "avatarBId");
            battleRuleVersion = defaultVersion(battleRuleVersion, DEFAULT_BATTLE_RULE_VERSION);
            scoringRuleVersion = defaultVersion(scoringRuleVersion, DEFAULT_SCORING_RULE_VERSION);
            progressionRuleVersion = defaultVersion(progressionRuleVersion, DEFAULT_PROGRESSION_RULE_VERSION);
        }

        private static String requireAlias(String alias, String name) {
            Objects.requireNonNull(alias, name);
            String t = alias.strip();
            if (t.isEmpty() || t.length() > 120) {
                throw new IllegalArgumentException(name + " invalid");
            }
            return t;
        }

        private static String defaultVersion(String value, String fallback) {
            if (value == null || value.isBlank()) {
                return fallback;
            }
            String t = value.strip();
            if (t.length() > 40) {
                throw new IllegalArgumentException("rule version too long");
            }
            return t;
        }
    }

    public record CreateBattleResult(
            UUID battleId,
            BattleState state,
            String language,
            UUID competitionVersionId,
            UUID participantAId,
            UUID participantBId,
            UUID accountAId,
            UUID accountBId,
            List<BattleEvent> events) {
        public CreateBattleResult {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(language, "language");
            Objects.requireNonNull(participantAId, "participantAId");
            Objects.requireNonNull(participantBId, "participantBId");
            Objects.requireNonNull(accountAId, "accountAId");
            Objects.requireNonNull(accountBId, "accountBId");
            events = List.copyOf(Objects.requireNonNull(events, "events"));
        }
    }

    public CreateBattleResult create(CreateBattleCommand command, ActorContext actor) {
        if (command == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Command and actor context are required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        // Either participant (or an internal matchmaking principal that is one of them) may create.
        UUID actorId = actor.accountId().orElseThrow();
        if (!actorId.equals(command.accountAId()) && !actorId.equals(command.accountBId())) {
            throw new ObjectForbiddenException();
        }
        return createInternal(command, actor.correlationId());
    }

    /** Internal matchmaking hook without HTTP actor (server-to-server). */
    public CreateBattleResult createFromReservation(CreateBattleCommand command, UUID correlationId) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(correlationId, "correlationId");
        return createInternal(command, correlationId);
    }

    private CreateBattleResult createInternal(CreateBattleCommand command, UUID correlationId) {
        if (battles.findByMatchReservation(command.matchReservationId()).isPresent()) {
            throw new StateConflictException();
        }

        Instant now = clock.instant();
        UUID battleId = UUID.randomUUID();
        BattleAggregate aggregate = BattleAggregate.createFromAcceptedMatch(
                battleId,
                command.matchReservationId(),
                command.language(),
                command.competitionVersionId(),
                command.accountAId(),
                command.publicAliasA(),
                command.avatarAId(),
                command.accountBId(),
                command.publicAliasB(),
                command.avatarBId(),
                command.battleRuleVersion(),
                command.scoringRuleVersion(),
                command.progressionRuleVersion(),
                now,
                correlationId);

        Battle snapshot = aggregate.toBattleSnapshot();
        battles.create(snapshot);
        BattleParticipant seatA = null;
        BattleParticipant seatB = null;
        for (BattleParticipant p : aggregate.participants()) {
            BattleParticipant saved = participants.assignSeat(p);
            if ("A".equals(saved.seat())) {
                seatA = saved;
            } else {
                seatB = saved;
            }
        }
        Objects.requireNonNull(seatA, "seatA");
        Objects.requireNonNull(seatB, "seatB");

        List<BattleEvent> events = aggregate.pullEvents();
        return new CreateBattleResult(
                battleId,
                BattleState.RESERVED,
                command.language(),
                command.competitionVersionId(),
                seatA.id(),
                seatB.id(),
                command.accountAId(),
                command.accountBId(),
                events);
    }
}
