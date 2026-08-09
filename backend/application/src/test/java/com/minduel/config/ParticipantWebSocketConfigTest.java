package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minduel.battle.api.ws.WebSocketGateway;
import com.minduel.battle.application.BattleSnapshotResult;
import com.minduel.battle.application.GetBattleSnapshotUseCase;
import com.minduel.battle.infrastructure.ws.ReplayBufferRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.data.redis.connection.Message;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

class ParticipantWebSocketConfigTest {
    @Test
    void deliversOnlyEventsAddressedToAuthenticatedAccount() throws Exception {
        UUID accountId = UUID.randomUUID();
        WebSocketSession session = Mockito.mock(WebSocketSession.class);
        HashMap<String, Object> attributes = new HashMap<>();
        attributes.put(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE, accountId);
        when(session.getAttributes()).thenReturn(attributes);
        when(session.isOpen()).thenReturn(true);

        var handler = new ParticipantWebSocketConfig.ParticipantEventWebSocketHandler(65_536);
        handler.afterConnectionEstablished(session);
        handler.onMessage(message(UUID.randomUUID(), "{\"type\":\"MATCH_FOUND\"}"), new byte[0]);
        verify(session, never()).sendMessage(ArgumentMatchers.any());

        handler.onMessage(message(accountId, "{\"type\":\"MATCH_FOUND\"}"), new byte[0]);
        verify(session)
                .sendMessage(ArgumentMatchers.argThat(message ->
                        message instanceof TextMessage text && text.getPayload().equals("{\"type\":\"MATCH_FOUND\"}")));
    }

    @Test
    void routesInboundTextThroughTheAuthenticatedStrictGateway() throws Exception {
        UUID accountId = UUID.randomUUID();
        WebSocketSession session = Mockito.mock(WebSocketSession.class);
        WebSocketGateway gateway = Mockito.mock(WebSocketGateway.class);
        HashMap<String, Object> attributes = new HashMap<>();
        attributes.put(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE, accountId);
        attributes.put(CorrelationHandshakeInterceptor.AUTHORIZATION_ATTRIBUTE, "Bearer access-token");
        attributes.put(CorrelationHandshakeInterceptor.SCHEMA_ATTRIBUTE, "1.0");
        when(session.getAttributes()).thenReturn(attributes);
        when(session.isOpen()).thenReturn(true);
        when(gateway.onTextFrame(any(UUID.class), eq("{\"schemaVersion\":\"1.0\"}")))
                .thenReturn(WebSocketGateway.DispatchResult.APPLIED);

        var handler = new ParticipantWebSocketConfig.ParticipantEventWebSocketHandler(65_536, gateway);
        handler.afterConnectionEstablished(session);
        handler.handleTextMessage(session, new TextMessage("{\"schemaVersion\":\"1.0\"}"));

        verify(gateway).upgrade(any(WebSocketGateway.UpgradeRequest.class));
        verify(gateway).onTextFrame(any(UUID.class), eq("{\"schemaVersion\":\"1.0\"}"));
        verify(session)
                .sendMessage(ArgumentMatchers.argThat(message ->
                        message instanceof TextMessage text && text.getPayload().contains("\"outcome\":\"APPLIED\"")));
    }

    @Test
    void sendsARecipientSafeStateSnapshotWhenTheReplayWindowCannotSatisfyRecovery() throws Exception {
        UUID accountId = UUID.randomUUID();
        UUID battleId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();
        UUID opponentId = UUID.randomUUID();
        WebSocketSession session = Mockito.mock(WebSocketSession.class);
        WebSocketGateway gateway = Mockito.mock(WebSocketGateway.class);
        ReplayBufferRepository replay = Mockito.mock(ReplayBufferRepository.class);
        HashMap<String, Object> attributes = new HashMap<>();
        attributes.put(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE, accountId);
        attributes.put(CorrelationHandshakeInterceptor.AUTHORIZATION_ATTRIBUTE, "Bearer access-token");
        attributes.put(CorrelationHandshakeInterceptor.SCHEMA_ATTRIBUTE, "1.0");
        attributes.put(
                CorrelationHandshakeInterceptor.ATTRIBUTE, UUID.randomUUID().toString());
        attributes.put(CorrelationHandshakeInterceptor.RECOVERY_BATTLE_ATTRIBUTE, battleId);
        attributes.put(CorrelationHandshakeInterceptor.RECOVERY_SEQUENCE_ATTRIBUTE, 4L);
        when(session.getAttributes()).thenReturn(attributes);
        when(session.isOpen()).thenReturn(true);
        when(replay.replayAfter(battleId, accountId, 4, "1.0"))
                .thenReturn(ReplayBufferRepository.ReplayResult.snapshotRequired(
                        ReplayBufferRepository.SnapshotReason.BUFFER_EMPTY));
        GetBattleSnapshotUseCase snapshots = (query, actor) -> new BattleSnapshotResult(
                battleId,
                BattleSnapshotResult.State.ACTIVE,
                7,
                java.time.OffsetDateTime.parse("2026-08-07T12:01:00Z"),
                new BattleSnapshotResult.ParticipantState(participantId, true, true, true),
                new BattleSnapshotResult.SafeOpponent(opponentId, "Opponent", "avatar-1", true, true));
        var handler = new ParticipantWebSocketConfig.ParticipantEventWebSocketHandler(
                65_536,
                gateway,
                replay,
                snapshots,
                new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules(),
                Clock.fixed(Instant.parse("2026-08-07T12:00:00Z"), ZoneOffset.UTC));

        handler.afterConnectionEstablished(session);

        verify(session).sendMessage(ArgumentMatchers.argThat(message -> {
            if (!(message instanceof TextMessage text)) return false;
            assertThat(text.getPayload())
                    .contains("\"type\":\"STATE_SNAPSHOT\"", "\"sequence\":7")
                    .doesNotContain("strike", "receivedScore", "ownSubmittedScore");
            return true;
        }));
    }

    private static Message message(UUID accountId, String payload) {
        Message message = Mockito.mock(Message.class);
        when(message.getChannel()).thenReturn(("participant-events:" + accountId).getBytes(StandardCharsets.UTF_8));
        when(message.getBody()).thenReturn(payload.getBytes(StandardCharsets.UTF_8));
        return message;
    }
}
