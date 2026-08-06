package com.minduel.config;

import com.minduel.common.context.CorrelationIdFilter;
import java.util.Map;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** Carries the authenticated HTTP handshake correlation into the WebSocket session. */
@Component
public final class CorrelationHandshakeInterceptor implements HandshakeInterceptor {
    public static final String ATTRIBUTE = "minduel.correlationId";

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler handler,
            Map<String, Object> attributes) {
        String correlationId = request.getHeaders().getFirst(CorrelationIdFilter.HEADER_NAME);
        if (correlationId == null || correlationId.isBlank()) {
            throw new IllegalStateException("WebSocket handshake passed correlation filter without an id");
        }
        attributes.put(ATTRIBUTE, correlationId);
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler, Exception exception) {}
}
