package com.minduel.config;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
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

    private static Message message(UUID accountId, String payload) {
        Message message = Mockito.mock(Message.class);
        when(message.getChannel()).thenReturn(("participant-events:" + accountId).getBytes(StandardCharsets.UTF_8));
        when(message.getBody()).thenReturn(payload.getBytes(StandardCharsets.UTF_8));
        return message;
    }
}
