package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.minduel.common.context.CorrelationIdFilter;
import java.util.HashMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.socket.WebSocketHandler;

class CorrelationHandshakeInterceptorTest {
    @Test
    void propagatesHttpCorrelationIntoWebSocketAttributes() {
        String correlationId = "0198b1b4-0000-7000-8000-000000000001";
        UUID accountId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        MockHttpServletRequest servlet = new MockHttpServletRequest();
        servlet.addHeader(CorrelationIdFilter.HEADER_NAME, correlationId);
        servlet.setAttribute(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE, accountId);
        servlet.setAttribute(AccessTokenAuthenticationFilter.SESSION_ATTRIBUTE, sessionId);
        ServletServerHttpRequest request = new ServletServerHttpRequest(servlet);
        var attributes = new HashMap<String, Object>();

        boolean accepted = new CorrelationHandshakeInterceptor()
                .beforeHandshake(
                        request,
                        Mockito.mock(ServerHttpResponse.class),
                        Mockito.mock(WebSocketHandler.class),
                        attributes);

        assertThat(accepted).isTrue();
        assertThat(attributes)
                .containsEntry(CorrelationHandshakeInterceptor.ATTRIBUTE, correlationId)
                .containsEntry(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE, accountId)
                .containsEntry(AccessTokenAuthenticationFilter.SESSION_ATTRIBUTE, sessionId);
    }
}
