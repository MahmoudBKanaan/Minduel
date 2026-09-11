package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.E2eeKeyEnvelopeService;
import com.minduel.battle.application.media.IssueMediaGrantUseCase;
import com.minduel.battle.application.media.LiveKitCredentialSource;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
import com.minduel.battle.application.media.MediaGrantPolicy;
import com.minduel.battle.application.media.MediaGrantPort.IceServer;
import com.minduel.battle.application.media.MediaGrantPort.MediaRoom;
import com.minduel.battle.application.media.MediaLifecycleService;
import com.minduel.battle.application.media.MediaLifecycleService.LifecyclePhase;
import com.minduel.battle.application.media.MediaLifecycleService.ReadyChannel;
import com.minduel.battle.application.port.BattleAggregatePort;
import com.minduel.battle.domain.BattleAggregate;
import com.minduel.battle.domain.BattleCommand.ConnectControl;
import com.minduel.battle.domain.BattleCommand.ConnectMedia;
import com.minduel.battle.infrastructure.livekit.LiveKitMediaGrantAdapter;
import com.minduel.battle.testutil.TestE2eeClient;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1368: media lifecycle integration — room after acceptance, closure on termination (KB
 * §24.5).
 */
@DisplayName("1368 MediaLifecycleIntegration")
final class MediaLifecycleIntegrationTest {
    private static final Instant T0 = Instant.parse("2026-07-27T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private LiveKitMediaGrantAdapter adapter;
    private E2eeKeyEnvelopeService e2ee;
    private MediaLifecycleService lifecycle;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        LiveKitCredentialSource credentials = () -> new LiveKitCredentials(
                "integration-key",
                "integration-secret",
                URI.create("wss://livekit.local.invalid"),
                List.of(new IceServer(List.of(URI.create("turns:turn.local.invalid:5349")), "u", "p")));
        adapter = new LiveKitMediaGrantAdapter(credentials, CLOCK);
        e2ee = new E2eeKeyEnvelopeService();
        IssueMediaGrantUseCase grants = new IssueMediaGrantUseCase(aggregates, adapter, e2ee, CLOCK);
        lifecycle = new MediaLifecycleService(adapter, e2ee, grants, aggregates, CLOCK);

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
        aggregates.put(battle);
    }

    @Test
    void createsRoomAfterBothAcceptAndClosesOnTerminationDestroyingKeys() {
        assertFalse(adapter.hasRoom(battleId));

        // Both accepted → room created
        MediaRoom room = lifecycle.onBothParticipantsAccepted(battleId);
        assertTrue(room.roomName().matches("mr_[0-9a-f]{32}"));
        assertFalse(room.roomName().contains(battleId.toString()));
        assertTrue(adapter.hasRoom(battleId));
        assertEquals(
                LifecyclePhase.ROOM_CREATED,
                lifecycle.snapshot(battleId).orElseThrow().phase());

        // Both control + media ready
        lifecycle.markReady(battleId, accountA, ReadyChannel.CONTROL);
        lifecycle.markReady(battleId, accountA, ReadyChannel.MEDIA);
        lifecycle.markReady(battleId, accountB, ReadyChannel.CONTROL);
        lifecycle.markReady(battleId, accountB, ReadyChannel.MEDIA);
        assertTrue(lifecycle.isMediaReady(battleId));
        assertEquals(
                LifecyclePhase.MEDIA_READY,
                lifecycle.snapshot(battleId).orElseThrow().phase());

        // Simulate in-battle E2EE material then terminate
        e2ee.wrapForParticipant(battleId, accountA, TestE2eeClient.publicKeyOnce());
        e2ee.wrapForParticipant(battleId, accountB, TestE2eeClient.publicKeyOnce());
        assertTrue(e2ee.hasInMemoryKey(battleId));

        lifecycle.onBattleTerminated(battleId, MediaGrantPolicy.RevocationReason.BATTLE_TERMINATION);

        assertFalse(adapter.hasRoom(battleId));
        assertFalse(e2ee.hasInMemoryKey(battleId));
        assertEquals(
                LifecyclePhase.TERMINATED,
                lifecycle.snapshot(battleId).orElseThrow().phase());
        assertEquals(0, adapter.activeIdentities(room.roomName()).size());
    }

    @Test
    void roomCreationIsIdempotentAfterAcceptance() {
        MediaRoom first = lifecycle.onBothParticipantsAccepted(battleId);
        MediaRoom second = lifecycle.onBothParticipantsAccepted(battleId);
        assertEquals(first.roomName(), second.roomName());
        assertEquals(first.createdAt(), second.createdAt());
        assertTrue(adapter.hasRoom(battleId));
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
