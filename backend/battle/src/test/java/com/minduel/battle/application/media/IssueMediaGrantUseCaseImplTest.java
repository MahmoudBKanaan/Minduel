package com.minduel.battle.application.media;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.ActorContext;
import com.minduel.battle.application.AuthenticationFailureException;
import com.minduel.battle.application.GetMediaGrantCommand;
import com.minduel.battle.application.MediaGrantResult;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.StateConflictException;
import com.minduel.battle.application.media.LiveKitCredentialSource.LiveKitCredentials;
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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1357 IssueMediaGrantUseCase (media package)")
final class IssueMediaGrantUseCaseImplTest {
    private static final Instant T0 = Instant.parse("2026-07-26T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryAggregates aggregates;
    private IssueMediaGrantUseCase useCase;
    private UUID battleId;
    private UUID accountA;
    private UUID accountB;
    private UUID participantAId;

    @BeforeEach
    void setUp() {
        aggregates = new InMemoryAggregates();
        LiveKitCredentialSource credentials = () -> new LiveKitCredentials(
                "lk-key",
                "lk-secret-value",
                URI.create("wss://media.example.invalid"),
                List.of(new IceServer(List.of(URI.create("turns:turn.example.invalid")), "u", "c")));
        LiveKitMediaGrantAdapter adapter = new LiveKitMediaGrantAdapter(credentials, CLOCK);
        useCase = new IssueMediaGrantUseCase(aggregates, adapter, new E2eeKeyEnvelopeService(), CLOCK);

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
    void issuesSingleUseGrantForEligibleParticipant() {
        MediaGrantResult result = useCase.issue(command(participantAId, "media-grant-key-01"), actor(accountA));
        assertEquals("wss", result.serverUrl().getScheme());
        assertTrue(result.roomName().matches("mr_[0-9a-f]{32}"));
        assertFalse(result.roomName().contains(battleId.toString()));
        assertNotNull(result.participantToken());
        String tokenPayload = new String(
                java.util.Base64.getUrlDecoder()
                        .decode(result.participantToken().split("\\.")[1]),
                java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(tokenPayload.contains(accountA.toString()));
        assertFalse(tokenPayload.contains(battleId.toString()));
        assertTrue(tokenPayload.contains("mp_"));
        assertTrue(result.expiresAt().isAfter(java.time.OffsetDateTime.ofInstant(T0, ZoneOffset.UTC)));
        assertTrue(result.e2eeEnvelope().startsWith("v2."));
        assertFalseEmptyIce(result);

        // Idempotent replay
        MediaGrantResult replay = useCase.issue(command(participantAId, "media-grant-key-01"), actor(accountA));
        assertEquals(result.participantToken(), replay.participantToken());
        assertEquals(result.e2eeEnvelope(), replay.e2eeEnvelope());
    }

    @Test
    void rejectsUnauthenticatedActorAndNonParticipant() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.issue(
                        command(participantAId, "media-grant-key-02"),
                        new ActorContext(UUID.randomUUID(), Optional.empty(), "test")));
        assertThrows(
                ObjectForbiddenException.class,
                () -> useCase.issue(command(participantAId, "media-grant-key-03"), actor(UUID.randomUUID())));
    }

    @Test
    void rejectsUnsupportedProtocolAndWrongSession() {
        GetMediaGrantCommand badProtocol = new GetMediaGrantCommand(
                battleId, participantAId, "legacy-0", TestE2eeClient.publicKeyOnce(), "media-grant-key-04");
        assertThrows(StateConflictException.class, () -> useCase.issue(badProtocol, actor(accountA)));

        GetMediaGrantCommand badSession = new GetMediaGrantCommand(
                battleId, UUID.randomUUID(), "1", TestE2eeClient.publicKeyOnce(), "media-grant-key-05");
        assertThrows(ObjectForbiddenException.class, () -> useCase.issue(badSession, actor(accountA)));
    }

    @Test
    void releaseBattleMediaDestroysE2eeKey() {
        E2eeKeyEnvelopeService envelopes = new E2eeKeyEnvelopeService();
        LiveKitCredentialSource credentials = () -> new LiveKitCredentials(
                "k",
                "s",
                URI.create("wss://media.example.invalid"),
                List.of(new IceServer(List.of(URI.create("turns:turn.example.invalid")), null, null)));
        IssueMediaGrantUseCase local = new IssueMediaGrantUseCase(
                aggregates, new LiveKitMediaGrantAdapter(credentials, CLOCK), envelopes, CLOCK);
        local.issue(command(participantAId, "media-grant-key-06"), actor(accountA));
        assertTrue(envelopes.hasInMemoryKey(battleId));
        local.releaseBattleMedia(battleId);
        assertTrue(!envelopes.hasInMemoryKey(battleId));
    }

    @Test
    void reconnectGrantIsReissuedOnlyWhileCurrentEligibilityStillPasses() {
        AtomicBoolean eligible = new AtomicBoolean(true);
        LiveKitCredentialSource credentials = () -> new LiveKitCredentials(
                "lk-key",
                "lk-secret-value",
                URI.create("wss://media.example.invalid"),
                List.of(new IceServer(List.of(URI.create("turns:turn.example.invalid")), "u", "c")));
        IssueMediaGrantUseCase reconnect = new IssueMediaGrantUseCase(
                aggregates,
                new LiveKitMediaGrantAdapter(credentials, CLOCK),
                new E2eeKeyEnvelopeService(),
                ignored -> eligible.get(),
                CLOCK);
        reconnect.issue(command(participantAId, "reconnect-grant-01"), actor(accountA));
        reconnect.revokeActiveGrant(battleId, accountA, MediaGrantPolicy.RevocationReason.EXPIRED);

        eligible.set(false);
        assertThrows(
                ObjectForbiddenException.class,
                () -> reconnect.issue(command(participantAId, "reconnect-grant-02"), actor(accountA)));

        eligible.set(true);
        MediaGrantResult reissued = reconnect.issue(command(participantAId, "reconnect-grant-03"), actor(accountA));
        assertNotNull(reissued.participantToken());
    }

    private GetMediaGrantCommand command(UUID sessionId, String idempotency) {
        return new GetMediaGrantCommand(battleId, sessionId, "1", TestE2eeClient.publicKeyOnce(), idempotency);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private static void assertFalseEmptyIce(MediaGrantResult result) {
        assertNotNull(result.iceServers());
        assertTrue(!result.iceServers().isEmpty());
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
