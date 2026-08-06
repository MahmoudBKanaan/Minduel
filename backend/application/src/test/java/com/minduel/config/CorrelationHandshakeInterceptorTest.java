package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.minduel.common.context.CorrelationIdFilter;
import java.util.HashMap;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;

class CorrelationHandshakeInterceptorTest {
    @Test
    void propagatesHttpCorrelationIntoWebSocketAttributes() {
        String correlationId = "0198b1b4-0000-7000-8000-000000000001";
        ServerHttpRequest request = Mockito.mock(ServerHttpRequest.class);
        HttpHeaders headers = new HttpHeaders();
        headers.set(CorrelationIdFilter.HEADER_NAME, correlationId);
        Mockito.when(request.getHeaders()).thenReturn(headers);
        var attributes = new HashMap<String, Object>();

        boolean accepted = new CorrelationHandshakeInterceptor()
                .beforeHandshake(
                        request,
                        Mockito.mock(ServerHttpResponse.class),
                        Mockito.mock(WebSocketHandler.class),
                        attributes);

        assertThat(accepted).isTrue();
        assertThat(attributes).containsEntry(CorrelationHandshakeInterceptor.ATTRIBUTE, correlationId);
    }
}
