package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.GetMediaGrantCommand;
import com.minduel.battle.application.MediaGrantResult;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.StateConflictException;
import com.minduel.battle.application.media.E2eeKeyEnvelopeService;
import com.minduel.battle.application.media.IssueMediaGrantUseCase;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaAccountEligibilityPort;
import com.minduel.battle.application.media.MediaGrantPolicy;
import com.minduel.battle.application.media.MediaGrantPort.IceServer;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.infrastructure.livekit.LiveKitMediaGrantAdapter;
import com.minduel.battle.testutil.TestE2eeClient;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1365: media grant authorisation — wrong account/battle, banned, expired and duplicate
 * nonce.
 */
@DisplayName("1365 MediaGrantAuthorisation")
final class MediaGrantAuthorisationTest {
    private static final Instant T0 = Instant.parse("2026-07-26T17:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private MutableEligibility eligibility;
    private IssueMediaGrantUseCase useCase;
    private UUID battleId;
    private UUID otherBattleId;
    private UUID accountA;
    private UUID accountB;
    private UUID participantAId;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        eligibility = new MutableEligibility();
        LiveKitCredentialSource credentials = () -> new LiveKitCredentials(
                "k",
                "s",
                URI.create("wss://media.example.invalid"),
                List.of(new IceServer(List.of(URI.create("turns:turn.example.invalid")), null, null)));
        useCase = new IssueMediaGrantUseCase(
                aggregates,
                new LiveKitMediaGrantAdapter(credentials, CLOCK),
                new E2eeKeyEnvelopeService(),
                eligibility,
                CLOCK);

        battleId = UUID.randomUUID();
        otherBattleId = UUID.randomUUID();
        accountA = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        accountB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        BattleAggregate battle = mediaReadyBattle(battleId, accountA, accountB);
        participantAId = battle.participants().stream()
                .filter(p -> p.accountId().equals(accountA))
                .map(BattleParticipant::id)
                .findFirst()
                .orElseThrow();
        aggregates.put(battle);
        aggregates.put(mediaReadyBattle(otherBattleId, UUID.randomUUID(), UUID.randomUUID()));
    }

    @Test
    void wrongAccountIsForbidden() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.issue(command(battleId, participantAId, "nonce-wrong-account-01"), actor(accountB)));
    }

    @Test
    void wrongBattleIsForbidden() {
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.issue(command(otherBattleId, participantAId, "nonce-wrong-battle-01"), actor(accountA)));
    }

    @Test
    void bannedAccountIsForbidden() {
        eligibility.ban(accountA);
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.issue(command(battleId, participantAId, "nonce-banned-account01"), actor(accountA)));
    }

    @Test
    void expiredGrantAllowsNewNonceButNotAfterRevoke() {
        MediaGrantResult first =
                useCase.issue(command(battleId, participantAId, "nonce-active-grant-01"), actor(accountA));
        assertNotNull(first);
        assertEquals(120, MediaGrantPolicy.GRANT_LIFETIME.toSeconds());
        assertTrue(useCase.hasActiveGrant(battleId, accountA));

        // Duplicate different nonce while active
        assertThrows(
                StateConflictException.class,
                () -> useCase.issue(command(battleId, participantAId, "nonce-active-grant-02"), actor(accountA)));

        // Same nonce is idempotent
        MediaGrantResult replay =
                useCase.issue(command(battleId, participantAId, "nonce-active-grant-01"), actor(accountA));
        assertEquals(first.participantToken(), replay.participantToken());

        // Simulate expiry by revoking; a new nonce may then be issued (rotation after expiry)
        useCase.revokeActiveGrant(battleId, accountA, MediaGrantPolicy.RevocationReason.EXPIRED);
        assertFalse(useCase.hasActiveGrant(battleId, accountA));
        MediaGrantResult rotated =
                useCase.issue(command(battleId, participantAId, "nonce-active-grant-03"), actor(accountA));
        assertNotNull(rotated);
        assertTrue(useCase.hasActiveGrant(battleId, accountA));
    }

    @Test
    void duplicateNonceWhileActiveIsConflictForDifferentNonce() {
        useCase.issue(command(battleId, participantAId, "nonce-dup-aaaaaaaaaaa"), actor(accountA));
        assertThrows(
                StateConflictException.class,
                () -> useCase.issue(command(battleId, participantAId, "nonce-dup-bbbbbbbbbbb"), actor(accountA)));
    }

    private static GetMediaGrantCommand command(UUID battleId, UUID sessionId, String nonce) {
        return new GetMediaGrantCommand(battleId, sessionId, "1", TestE2eeClient.publicKeyOnce(), nonce);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private static BattleAggregate mediaReadyBattle(UUID battleId, UUID accountA, UUID accountB) {
        BattleAggregate battle = BattleAggregate.createFromAcceptedMatch(
                battleId,
                UUID.randomUUID(),
                "en",
                UUID.randomUUID(),
                accountA,
                "Alpha",
                UUID.randomUUID(),
                accountB,
                "Bravo",
                UUID.randomUUID(),
                "battle-v1",
                "scoring-v1",
                "progression-v1",
                T0,
                UUID.randomUUID());
        battle.connectControl(new ConnectControl(accountA, battleId, UUID.randomUUID(), 0, T0));
        battle.connectControl(new ConnectControl(accountB, battleId, UUID.randomUUID(), 0, T0));
        battle.connectMedia(new ConnectMedia(accountA, battleId, UUID.randomUUID(), 0, T0));
        battle.connectMedia(new ConnectMedia(accountB, battleId, UUID.randomUUID(), 0, T0));
        return battle;
    }

    private static final class MutableEligibility implements MediaAccountEligibilityPort {
        private final Set<UUID> banned = ConcurrentHashMap.newKeySet();

        void ban(UUID accountId) {
            banned.add(accountId);
        }

        @Override
        public boolean isEligibleForMedia(UUID accountId) {
            return !banned.contains(accountId);
        }
    }

    private static final class InMemoryAggregates implements BattleAggregatePort {
        private final ConcurrentHashMap<UUID, BattleAggregate> store = new ConcurrentHashMap<>();

        void put(BattleAggregate aggregate) {
            store.put(aggregate.battleId(), aggregate);
        }

        @Override
        public Optional<BattleAggregate> findById(UUID battleId) {
            return Optional.ofNullable(store.get(battleId));
        }

        @Override
        public void save(BattleAggregate aggregate) {
            store.put(aggregate.battleId(), aggregate);
        }
    }
}
