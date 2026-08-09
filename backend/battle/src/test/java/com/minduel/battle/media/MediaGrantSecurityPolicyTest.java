package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.GetMediaGrantCommand;
import com.minduel.battle.application.media.E2eeKeyEnvelopeService;
import com.minduel.battle.application.media.IssueMediaGrantUseCase;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantPolicy;
import com.minduel.battle.application.media.MediaGrantPolicy.RevocationReason;
import com.minduel.battle.application.media.MediaGrantPort.IceServer;
import com.minduel.battle.application.media.MediaLifecycleService;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.infrastructure.livekit.LiveKitMediaGrantAdapter;
import com.minduel.battle.testutil.TestE2eeClient;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Ticket 1364: 120s grant lifetime, one nonce per account+battle, revoke paths. */
@DisplayName("1364 MediaGrant security policy")
final class MediaGrantSecurityPolicyTest {
    private static final Instant T0 = Instant.parse("2026-07-26T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private IssueMediaGrantUseCase useCase;
    private MediaLifecycleService lifecycle;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID participantAId;

    @BeforeEach
    void setUp() {
        InMemoryAggregates aggregates = new InMemoryAggregates();
        LiveKitCredentialSource credentials = () -> new LiveKitCredentials(
                "k",
                "s",
                URI.create("wss://media.example.invalid"),
                List.of(new IceServer(List.of(URI.create("turns:turn.example.invalid")), null, null)));
        LiveKitMediaGrantAdapter adapter = new LiveKitMediaGrantAdapter(credentials, CLOCK);
        E2eeKeyEnvelopeService e2ee = new E2eeKeyEnvelopeService();
        useCase = new IssueMediaGrantUseCase(aggregates, adapter, e2ee, CLOCK);
        lifecycle = new MediaLifecycleService(adapter, e2ee, useCase, aggregates, CLOCK);

        battleId = UUID.randomUUID();
        accountA = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        accountB = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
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
        participantAId = battle.participants().stream()
                .filter(p -> p.accountId().equals(accountA))
                .map(BattleParticipant::id)
                .findFirst()
                .orElseThrow();
        aggregates.put(battle);
    }

    @Test
    void grantLifetimeIsOneHundredTwentySecondsAndTurnTtlThreeHundred() {
        assertEquals(Duration.ofSeconds(120), MediaGrantPolicy.GRANT_LIFETIME);
        assertEquals(Duration.ofSeconds(120), IssueMediaGrantUseCase.grantLifetime());
        assertEquals(Duration.ofSeconds(300), MediaGrantPolicy.TURN_CREDENTIAL_TTL);
        assertEquals(1, MediaGrantPolicy.MAX_ACTIVE_NONCES_PER_ACCOUNT_BATTLE);
    }

    @Test
    void oneActiveNoncePerAccountBattle() {
        useCase.issue(cmd("nonce-policy-aaaaaaa1"), actor(accountA));
        assertEquals("nonce-policy-aaaaaaa1", useCase.activeNonce(battleId, accountA));
        assertThrows(
                com.minduel.battle.application.StateConflictException.class,
                () -> useCase.issue(cmd("nonce-policy-bbbbbbb2"), actor(accountA)));
    }

    @Test
    void revokeOnLeaveBanDeletionAndTermination() {
        useCase.issue(cmd("nonce-policy-ccccccc3"), actor(accountA));
        assertTrue(useCase.hasActiveGrant(battleId, accountA));

        lifecycle.onParticipantRemoved(battleId, accountA, RevocationReason.LEAVE);
        assertFalse(useCase.hasActiveGrant(battleId, accountA));

        useCase.issue(cmd("nonce-policy-ddddddd4"), actor(accountA));
        lifecycle.onParticipantRemoved(battleId, accountA, RevocationReason.BAN);
        assertFalse(useCase.hasActiveGrant(battleId, accountA));

        useCase.issue(cmd("nonce-policy-eeeeeee5"), actor(accountA));
        lifecycle.onParticipantRemoved(battleId, accountA, RevocationReason.DELETION);
        assertFalse(useCase.hasActiveGrant(battleId, accountA));

        useCase.issue(cmd("nonce-policy-fffffff6"), actor(accountA));
        lifecycle.onBattleTerminated(battleId, RevocationReason.BATTLE_TERMINATION);
        assertFalse(useCase.hasActiveGrant(battleId, accountA));
    }

    private GetMediaGrantCommand cmd(String nonce) {
        return new GetMediaGrantCommand(battleId, participantAId, "1", TestE2eeClient.publicKeyOnce(), nonce);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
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
