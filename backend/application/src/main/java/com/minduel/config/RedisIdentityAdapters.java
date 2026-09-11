package com.minduel.config;

import com.minduel.identity.application.port.IdentityRateLimitPort;
import com.minduel.identity.application.port.LiveEligibilityRevocationPort;
import com.minduel.identity.application.port.PresenceInvalidationPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

/** Redis-backed identity abuse coordination and session/presence invalidation. */
final class RedisIdentityAdapters
        implements IdentityRateLimitPort, PresenceInvalidationPort, LiveEligibilityRevocationPort {
    private static final DefaultRedisScript<Long> MAGIC_LINK_LIMIT = new DefaultRedisScript<>(
            "local a=redis.call('INCR',KEYS[1]); if a==1 then redis.call('EXPIRE',KEYS[1],ARGV[1]) end; "
                    + "local b=redis.call('INCR',KEYS[2]); if b==1 then redis.call('EXPIRE',KEYS[2],ARGV[1]) end; "
                    + "if a>tonumber(ARGV[2]) or b>tonumber(ARGV[3]) then return 0 else return 1 end",
            Long.class);
    private final StringRedisTemplate redis;

    RedisIdentityAdapters(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public boolean tryAcquireEmailAndIp(String emailLookupKey, String ipAddress) {
        Long allowed = redis.execute(
                MAGIC_LINK_LIMIT,
                List.of("identity:magic:email:" + digest(emailLookupKey), "identity:magic:ip:" + digest(ipAddress)),
                "900",
                "3",
                "10");
        return Long.valueOf(1).equals(allowed);
    }

    @Override
    public void invalidateSessionPresence(UUID accountId, UUID sessionId) {
        redis.delete(List.of(
                "identity:presence:session:" + sessionId,
                "identity:websocket:session:" + sessionId,
                "identity:account-session:" + accountId + ':' + sessionId));
        redis.convertAndSend("websocket-session-revoked", sessionId.toString());
    }

    @Override
    public void revokeQueueAndMediaEligibility(UUID accountId) {
        redis.delete(List.of(
                "matchmaking:queue:account:" + accountId,
                "battle:media:eligibility:" + accountId,
                "identity:presence:account:" + accountId));
        redis.convertAndSend("websocket-account-revoked", accountId.toString());
    }

    private static String digest(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(bytes);
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
