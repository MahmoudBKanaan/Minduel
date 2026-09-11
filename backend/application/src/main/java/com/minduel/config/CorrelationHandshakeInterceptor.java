package com.minduel.config;

import com.minduel.common.context.CorrelationIdFilter;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** Carries the authenticated HTTP handshake correlation into the WebSocket session. */
@Component
public final class CorrelationHandshakeInterceptor implements HandshakeInterceptor {
    public static final String ATTRIBUTE = "minduel.correlationId";
    public static final String AUTHORIZATION_ATTRIBUTE = "minduel.authorization";
    public static final String SCHEMA_ATTRIBUTE = "minduel.websocketSchema";
    public static final String CLIENT_VERSION_HEADER = "X-Minduel-Client-Version";
    public static final String SUBPROTOCOL = "minduel.v1";
    public static final String RECOVERY_BATTLE_ATTRIBUTE = "minduel.recoveryBattleId";
    public static final String RECOVERY_SEQUENCE_ATTRIBUTE = "minduel.recoveryAfterSequence";
    private final String minimumClientVersion;

    public CorrelationHandshakeInterceptor() {
        this("1");
    }

    @Autowired
    public CorrelationHandshakeInterceptor(
            @Value("${minduel.protocol.minimum-version:1}") String minimumClientVersion) {
        this.minimumClientVersion = minimumClientVersion;
    }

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
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            return false;
        }
        Object accountId =
                servletRequest.getServletRequest().getAttribute(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE);
        Object sessionId =
                servletRequest.getServletRequest().getAttribute(AccessTokenAuthenticationFilter.SESSION_ATTRIBUTE);
        String authorization = request.getHeaders().getFirst(org.springframework.http.HttpHeaders.AUTHORIZATION);
        String clientVersion = request.getHeaders().getFirst(CLIENT_VERSION_HEADER);
        String offeredProtocols = request.getHeaders().getFirst("Sec-WebSocket-Protocol");
        if (!(accountId instanceof UUID)
                || !(sessionId instanceof UUID)
                || authorization == null
                || !authorization.startsWith("Bearer ")) {
            response.setStatusCode(org.springframework.http.HttpStatus.UNAUTHORIZED);
            return false;
        }
        if (!compatible(clientVersion, minimumClientVersion)
                || offeredProtocols == null
                || java.util.Arrays.stream(offeredProtocols.split(","))
                        .map(String::trim)
                        .noneMatch(SUBPROTOCOL::equals)) {
            response.setStatusCode(org.springframework.http.HttpStatus.UPGRADE_REQUIRED);
            return false;
        }
        attributes.put(AccessTokenAuthenticationFilter.ACCOUNT_ATTRIBUTE, accountId);
        attributes.put(AccessTokenAuthenticationFilter.SESSION_ATTRIBUTE, sessionId);
        attributes.put(AUTHORIZATION_ATTRIBUTE, authorization);
        attributes.put(SCHEMA_ATTRIBUTE, "1.0");
        String recoveryBattle = servletRequest.getServletRequest().getParameter("battleId");
        String recoverySequence = servletRequest.getServletRequest().getParameter("afterSequence");
        if (recoveryBattle != null || recoverySequence != null) {
            try {
                UUID battleId = UUID.fromString(recoveryBattle);
                long afterSequence = Long.parseLong(recoverySequence);
                if (afterSequence < -1) throw new IllegalArgumentException("negative recovery cursor");
                attributes.put(RECOVERY_BATTLE_ATTRIBUTE, battleId);
                attributes.put(RECOVERY_SEQUENCE_ATTRIBUTE, afterSequence);
            } catch (RuntimeException invalidRecoveryCursor) {
                response.setStatusCode(org.springframework.http.HttpStatus.BAD_REQUEST);
                return false;
            }
        }
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler, Exception exception) {}

    private static boolean compatible(String supplied, String minimum) {
        if (supplied == null || supplied.isBlank() || minimum == null || minimum.isBlank()) return false;
        try {
            String[] left = supplied.split("\\.");
            String[] right = minimum.split("\\.");
            int length = Math.max(left.length, right.length);
            for (int index = 0; index < length; index++) {
                int actual = index < left.length ? Integer.parseInt(left[index]) : 0;
                int required = index < right.length ? Integer.parseInt(right[index]) : 0;
                if (actual != required) return actual > required;
            }
            return true;
        } catch (NumberFormatException invalidVersion) {
            return false;
        }
    }
}
