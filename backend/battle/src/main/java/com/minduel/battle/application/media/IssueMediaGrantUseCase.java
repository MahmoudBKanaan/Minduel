package com.minduel.battle.application.media;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.AuthenticationFailureException;
import com.minduel.battle.application.GetMediaGrantCommand;
import com.minduel.battle.application.MediaGrantResult;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.StateConflictException;
import com.minduel.battle.application.media.MediaGrantPolicy.RevocationReason;
import com.minduel.battle.application.media.MediaGrantPort.CloseRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.CreateRoomCommand;
import com.minduel.battle.application.media.MediaGrantPort.IssueParticipantGrantCommand;
import com.minduel.battle.application.media.MediaGrantPort.MediaRoom;
import com.minduel.battle.application.media.MediaGrantPort.ParticipantGrant;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleState;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Issues short-lived LiveKit media grants (KB §24).
 *
 * <p>Grant lifetime is {@link MediaGrantPolicy#GRANT_LIFETIME} (120 seconds). Exactly one active
 * grant nonce is allowed per account+battle. Grants are revoked on ban, deletion, leave or battle
 * termination.
 */
@Service
public final class IssueMediaGrantUseCase implements com.minduel.battle.application.IssueMediaGrantUseCase {
    /** @deprecated use {@link MediaGrantPolicy#GRANT_LIFETIME} */
    @Deprecated
    public static final Duration DEFAULT_GRANT_TTL = MediaGrantPolicy.GRANT_LIFETIME;

    public static final Set<String> SUPPORTED_PROTOCOLS = Set.of("1", "1.0", "1.0.0");

    private static final Set<BattleState> GRANT_ELIGIBLE = Set.of(
            BattleState.CONNECTING_MEDIA,
            BattleState.NEGOTIATING_COMPETITION,
            BattleState.PREPARING_ROUNDS,
            BattleState.ACTIVE,
            BattleState.RECOVERING);

    private final BattleAggregatePort aggregates;
    private final MediaGrantPort mediaGrants;
    private final MediaBindingStore bindings;
    private final E2eeKeyEnvelopeService e2eeEnvelopes;
    private final MediaAccountEligibilityPort eligibility;
    private final Clock clock;

    /** battleId:accountId → active grant binding (one nonce). */
    private final ConcurrentHashMap<String, ActiveGrant> activeByAccountBattle = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public IssueMediaGrantUseCase(
            BattleAggregatePort aggregates,
            MediaGrantPort mediaGrants,
            E2eeKeyEnvelopeService e2eeEnvelopes,
            MediaAccountEligibilityPort eligibility,
            MediaBindingStore bindings,
            Clock clock) {
        this.aggregates = Objects.requireNonNull(aggregates, "aggregates");
        this.mediaGrants = Objects.requireNonNull(mediaGrants, "mediaGrants");
        this.bindings = Objects.requireNonNull(bindings, "bindings");
        this.e2eeEnvelopes = Objects.requireNonNull(e2eeEnvelopes, "e2eeEnvelopes");
        this.eligibility = Objects.requireNonNull(eligibility, "eligibility");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public IssueMediaGrantUseCase(
            BattleAggregatePort aggregates,
            MediaGrantPort mediaGrants,
            E2eeKeyEnvelopeService e2eeEnvelopes,
            MediaAccountEligibilityPort eligibility,
            Clock clock) {
        this(aggregates, mediaGrants, e2eeEnvelopes, eligibility, MediaBindingStore.inMemory(), clock);
    }

    /** Convenience for tests without eligibility port. */
    public IssueMediaGrantUseCase(
            BattleAggregatePort aggregates,
            MediaGrantPort mediaGrants,
            E2eeKeyEnvelopeService e2eeEnvelopes,
            Clock clock) {
        this(
                aggregates,
                mediaGrants,
                e2eeEnvelopes,
                MediaAccountEligibilityPort.allowAll(),
                MediaBindingStore.inMemory(),
                clock);
    }

    @Override
    public MediaGrantResult issueForOwnedActiveBattleAndSession(GetMediaGrantCommand command, ActorContext actor) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(actor, "actor");
        UUID accountId = actor.accountId().orElseThrow(AuthenticationFailureException::new);

        if (!eligibility.isEligibleForMedia(accountId)) {
            throw new ObjectForbiddenException();
        }

        if (!SUPPORTED_PROTOCOLS.contains(command.clientProtocolVersion().strip())) {
            throw new StateConflictException();
        }

        BattleAggregate battle = aggregates.findById(command.battleId()).orElseThrow(ObjectForbiddenException::new);

        if (battle.state().isTerminal() || !GRANT_ELIGIBLE.contains(battle.state())) {
            throw new StateConflictException();
        }

        BattleParticipant participant = battle.participants().stream()
                .filter(p -> p.accountId().equals(accountId))
                .findFirst()
                .orElseThrow(ObjectForbiddenException::new);

        if (participant.leftAt() != null) {
            throw new ObjectForbiddenException();
        }

        if (!command.participantSessionId().equals(participant.id())) {
            throw new ObjectForbiddenException();
        }

        String bindingKey = bindingKey(command.battleId(), accountId);
        Instant now = clock.instant();

        ActiveGrant existing = activeByAccountBattle.get(bindingKey);
        if (existing != null) {
            if (existing.revoked()) {
                throw new ObjectForbiddenException();
            }
            if (existing.expiresAt().isAfter(now) && existing.nonce().equals(command.idempotencyKey())) {
                // Idempotent replay of the same active nonce
                return existing.result();
            }
            if (existing.expiresAt().isAfter(now) && !existing.nonce().equals(command.idempotencyKey())) {
                // One active grant nonce per account+battle
                throw new StateConflictException();
            }
            // Expired — allow rotation with a new nonce
            activeByAccountBattle.remove(bindingKey, existing);
        }

        MediaBindingStore.RoomBinding roomBinding = bindings.roomForBattle(command.battleId());
        String roomName = roomBinding.roomName();
        MediaRoom room = mediaGrants.createRoom(new CreateRoomCommand(command.battleId(), roomName));

        Duration ttl = MediaGrantPolicy.GRANT_LIFETIME;
        Instant expiresAt = now.plus(ttl);
        String identity = bindings.participantForBattle(command.battleId(), accountId, participant.seat())
                .participantIdentity();
        MediaGrantClaims claims = MediaGrantClaims.battleAudioOnly(identity, participant.seat(), roomName, expiresAt);

        IssueParticipantGrantCommand grantCommand = new IssueParticipantGrantCommand(
                command.battleId(), room.roomName(), identity, participant.seat(), ttl, claims);
        mediaGrants.authorizeParticipant(grantCommand);
        ParticipantGrant grant = mediaGrants.issueParticipantGrant(grantCommand);
        bindings.markParticipantAuthorized(command.battleId(), accountId);

        String envelope = e2eeEnvelopes.wrapForParticipant(command.battleId(), accountId, command.e2eePublicKey());

        MediaGrantResult result = new MediaGrantResult(
                grant.serverUrl(),
                grant.roomName(),
                grant.participantToken(),
                OffsetDateTime.ofInstant(grant.expiresAt(), ZoneOffset.UTC),
                envelope,
                grant.iceServers().stream()
                        .map(s -> new MediaGrantResult.IceServer(s.urls(), s.username(), s.credential()))
                        .toList());

        ActiveGrant active = new ActiveGrant(
                command.idempotencyKey(), command.battleId(), accountId, identity, roomName, expiresAt, result, false);
        ActiveGrant raced = activeByAccountBattle.putIfAbsent(bindingKey, active);
        if (raced != null) {
            if (raced.nonce().equals(command.idempotencyKey()) && !raced.revoked()) {
                return raced.result();
            }
            throw new StateConflictException();
        }
        return result;
    }

    public boolean revokeActiveGrant(UUID battleId, UUID accountId, RevocationReason reason) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(reason, "reason");
        String bindingKey = bindingKey(battleId, accountId);
        ActiveGrant active = activeByAccountBattle.remove(bindingKey);
        if (active == null) {
            return false;
        }
        mediaGrants.revokeParticipant(
                new MediaGrantPort.RevokeParticipantCommand(battleId, active.roomName(), active.identity()));
        bindings.markParticipantRevoked(battleId, accountId, clock.instant());
        return true;
    }

    public void revokeAllForBattle(UUID battleId, RevocationReason reason) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(reason, "reason");
        for (Map.Entry<String, ActiveGrant> entry : activeByAccountBattle.entrySet()) {
            if (entry.getValue().battleId().equals(battleId)) {
                revokeActiveGrant(battleId, entry.getValue().accountId(), reason);
            }
        }
    }

    public boolean hasActiveGrant(UUID battleId, UUID accountId) {
        ActiveGrant active = activeByAccountBattle.get(bindingKey(battleId, accountId));
        return active != null && !active.revoked() && active.expiresAt().isAfter(clock.instant());
    }

    public String activeNonce(UUID battleId, UUID accountId) {
        ActiveGrant active = activeByAccountBattle.get(bindingKey(battleId, accountId));
        if (active == null || active.revoked() || !active.expiresAt().isAfter(clock.instant())) {
            return null;
        }
        return active.nonce();
    }

    public void releaseBattleMedia(UUID battleId) {
        Objects.requireNonNull(battleId, "battleId");
        revokeAllForBattle(battleId, RevocationReason.BATTLE_TERMINATION);
        bindings.findRoom(battleId).ifPresent(room -> {
            mediaGrants.closeRoom(new CloseRoomCommand(battleId, room.roomName()));
            bindings.markRoomClosed(battleId, clock.instant());
        });
        e2eeEnvelopes.destroyBattleKey(battleId);
    }

    public static Duration grantLifetime() {
        return MediaGrantPolicy.GRANT_LIFETIME;
    }

    MediaBindingStore bindingStore() {
        return bindings;
    }

    private static String bindingKey(UUID battleId, UUID accountId) {
        return battleId + ":" + accountId;
    }

    private record ActiveGrant(
            String nonce,
            UUID battleId,
            UUID accountId,
            String identity,
            String roomName,
            Instant expiresAt,
            MediaGrantResult result,
            boolean revoked) {
        ActiveGrant revokedCopy() {
            return new ActiveGrant(nonce, battleId, accountId, identity, roomName, expiresAt, result, true);
        }
    }
}
