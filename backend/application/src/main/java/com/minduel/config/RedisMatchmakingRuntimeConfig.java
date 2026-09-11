package com.minduel.config;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.application.port.AccountEligibilityPort;
import com.minduel.matchmaking.application.port.AdultPolicyEligibilityPort;
import com.minduel.matchmaking.application.port.AtomicMatchReservationPort;
import com.minduel.matchmaking.application.port.ChurnCooldownPort;
import com.minduel.matchmaking.application.port.JoinRateLimitPort;
import com.minduel.matchmaking.application.port.LiveContextPort;
import com.minduel.matchmaking.application.port.MatchingConsentPort;
import com.minduel.matchmaking.application.port.PresencePort;
import com.minduel.matchmaking.application.port.ProtocolCompatibilityPort;
import com.minduel.matchmaking.application.port.QueueRestorePort;
import com.minduel.matchmaking.application.port.RegionGroupPort;
import com.minduel.matchmaking.application.port.SessionValidationPort;
import com.minduel.matchmaking.config.QueueRateLimitConfiguration;
import com.minduel.matchmaking.domain.QueuePartition;
import com.minduel.matchmaking.infrastructure.redis.AtomicReservationScript;
import com.minduel.matchmaking.infrastructure.redis.RedisQueueCommands;
import com.minduel.matchmaking.infrastructure.redis.RedisQueueRepository;
import com.minduel.matchmaking.infrastructure.redis.RedisScriptException;
import com.minduel.matchmaking.infrastructure.redis.RedisScriptExecutor;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.ReturnType;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.jdbc.core.JdbcTemplate;

/** Real Redis coordination adapters for queueing, presence, live-context and rate limits. */
@Configuration(proxyBeanMethods = false)
class RedisMatchmakingRuntimeConfig {
    private static final Duration LIVE_CONTEXT_TTL = Duration.ofHours(2);
    private static final Duration CANCEL_COOLDOWN = Duration.ofSeconds(5);

    @Bean
    RedisQueueCommands redisQueueCommands(StringRedisTemplate redis) {
        return new SpringRedisQueueCommands(redis);
    }

    @Bean
    RedisScriptExecutor redisScriptExecutor(StringRedisTemplate redis) {
        return new SpringRedisScriptExecutor(redis);
    }

    @Bean
    AtomicReservationScript atomicReservationScript(RedisScriptExecutor executor) {
        return new AtomicReservationScript(executor);
    }

    @Bean
    AtomicMatchReservationPort atomicMatchReservationPort(AtomicReservationScript script, StringRedisTemplate redis) {
        return command -> {
            // The token is an internal, short-lived proof that all durable hard filters were checked
            // immediately before the atomic Redis transition.
            redis.opsForValue().set(command.eligibilityKey(), command.expectedEligibility(), Duration.ofSeconds(5));
            return script.execute(command);
        };
    }

    @Bean
    PresencePort presencePort(StringRedisTemplate redis, JdbcTemplate jdbc) {
        return (accountId, sessionId, now) -> {
            Integer active = jdbc.queryForObject(
                    "SELECT count(*) FROM minduel.session WHERE id=? AND account_id=? "
                            + "AND revoked_at IS NULL AND expires_at>?",
                    Integer.class,
                    sessionId,
                    accountId,
                    now);
            if (active == null || active != 1) {
                return false;
            }
            String key = RedisKeys.presence(accountId);
            redis.opsForHash()
                    .putAll(
                            key,
                            Map.of(
                                    RedisKeys.PRESENCE_FIELD_SESSION_ID, sessionId.toString(),
                                    RedisKeys.PRESENCE_FIELD_STATUS, "ONLINE",
                                    RedisKeys.PRESENCE_FIELD_LAST_SEEN_AT, now.toString()));
            return Boolean.TRUE.equals(redis.expire(key, RedisKeys.PRESENCE_TTL));
        };
    }

    @Bean
    SessionValidationPort sessionValidationPort(ObjectProvider<HttpServletRequest> requests, JdbcTemplate jdbc) {
        return accountId -> {
            HttpServletRequest request = requests.getIfAvailable();
            if (request == null) {
                return Optional.empty();
            }
            Object value = request.getAttribute(AccessTokenAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
            if (!(value instanceof AuthenticatedPrincipal principal)
                    || !principal.accountId().equals(accountId)) {
                return Optional.empty();
            }
            Integer active = jdbc.queryForObject(
                    "SELECT count(*) FROM minduel.session WHERE id=? AND account_id=? "
                            + "AND revoked_at IS NULL AND expires_at>now()",
                    Integer.class,
                    principal.sessionId(),
                    accountId);
            return active != null && active == 1 ? Optional.of(principal.sessionId()) : Optional.empty();
        };
    }

    @Bean
    JoinRateLimitPort joinRateLimitPort(StringRedisTemplate redis, QueueRateLimitConfiguration limits) {
        return accountId ->
                admit(redis, rateKey("join", accountId), limits.queueJoin().maxActions(), limits.queueJoinWindow());
    }

    @Bean
    ChurnCooldownPort churnCooldownPort(StringRedisTemplate redis, QueueRateLimitConfiguration limits) {
        return new ChurnCooldownPort() {
            @Override
            public Instant applyCancelCooldown(UUID accountId, Instant now) {
                boolean admitted = admit(
                        redis,
                        rateKey("cancel", accountId),
                        limits.queueCancel().maxActions(),
                        limits.queueCancelWindow());
                Duration cooldown = admitted ? CANCEL_COOLDOWN : limits.queueCancelWindow();
                Instant until = now.plus(cooldown);
                redis.opsForValue().set(cancelCooldownKey(accountId), until.toString(), cooldown);
                return until;
            }

            @Override
            public Optional<Instant> cooldownUntil(UUID accountId) {
                String value = redis.opsForValue().get(cancelCooldownKey(accountId));
                if (value == null) {
                    return Optional.empty();
                }
                try {
                    return Optional.of(Instant.parse(value));
                } catch (RuntimeException ignored) {
                    redis.delete(cancelCooldownKey(accountId));
                    return Optional.empty();
                }
            }
        };
    }

    @Bean
    QueueRestorePort queueRestorePort(
            StringRedisTemplate redis,
            RedisQueueCommands commands,
            JdbcTemplate jdbc,
            AccountEligibilityPort accounts,
            AdultPolicyEligibilityPort adultPolicies,
            MatchingConsentPort consent,
            java.time.Clock clock,
            QueueRateLimitConfiguration limits) {
        return (accountId, reasonCode) -> {
            if ("DECLINED".equals(reasonCode) || "LEASE_EXPIRED".equals(reasonCode)) {
                boolean admitted = admit(
                        redis,
                        rateKey("decline-timeout", accountId),
                        limits.matchDeclineOrTimeout().maxActions(),
                        limits.matchDeclineOrTimeoutWindow());
                if (!admitted) {
                    redis.opsForValue()
                            .set(
                                    "cooldown:matchmaking:" + accountId + ":decline-timeout",
                                    "restricted",
                                    limits.matchDeclineOrTimeoutWindow());
                }
            }
            if (!accounts.isActiveEligible(accountId)
                    || !adultPolicies.hasAdultAndRequiredPolicies(accountId)
                    || !consent.hasMatchingConsent(accountId)) {
                return false;
            }
            List<String> partitions = jdbc.query(
                    "SELECT score_components->>'partitionKey' FROM minduel.match_reservation "
                            + "WHERE (account_a_id=? OR account_b_id=?) AND state IN ('RELEASED','EXPIRED') "
                            + "AND jsonb_exists(score_components,'partitionKey') ORDER BY reserved_at DESC LIMIT 1",
                    (rs, row) -> rs.getString(1),
                    accountId,
                    accountId);
            if (partitions.isEmpty() || partitions.getFirst() == null) {
                return false;
            }
            QueuePartition partition;
            try {
                partition = QueuePartition.parseKey(partitions.getFirst());
            } catch (RuntimeException invalid) {
                return false;
            }
            UUID membershipId = UUID.randomUUID();
            Instant now = clock.instant();
            Map<String, String> fields = new LinkedHashMap<>();
            fields.put(RedisQueueRepository.FIELD_PARTITION, partition.key());
            fields.put(RedisQueueRepository.FIELD_MEMBERSHIP_ID, membershipId.toString());
            fields.put(RedisQueueRepository.FIELD_JOINED_AT, now.toString());
            fields.put(RedisQueueRepository.FIELD_HEARTBEAT_AT, now.toString());
            fields.put(RedisQueueRepository.FIELD_IDEMPOTENCY_KEY, "restore-" + membershipId);
            try {
                commands.enqueueAtomic(
                        partition.key(),
                        now.toEpochMilli(),
                        accountId.toString(),
                        RedisKeys.queueMember(accountId),
                        fields,
                        RedisKeys.QUEUE_MEMBER_TTL,
                        "idempotency:" + accountId + ":queue-restore:" + membershipId,
                        membershipId.toString(),
                        RedisKeys.IDEMPOTENCY_TTL,
                        RedisQueueRepository.QUEUE_ACCOUNTS_INDEX);
                return true;
            } catch (RedisScriptException conflict) {
                return false;
            }
        };
    }

    @Bean
    ProtocolCompatibilityPort protocolCompatibilityPort() {
        return raw -> {
            if (raw == null) {
                return Optional.empty();
            }
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "1", "1.0", "1.0.0", "v1" -> Optional.of("v1");
                case "webrtc-v1" -> Optional.of("webrtc-v1");
                default -> Optional.empty();
            };
        };
    }

    @Bean
    RegionGroupPort regionGroupPort() {
        // The local topology has one reachable media region. Network quality stays a score input,
        // not a partition that could strand otherwise compatible local participants.
        return (accountId, networkClass) -> "local";
    }

    @Bean
    LiveContextPort liveContextPort(StringRedisTemplate redis) {
        DefaultRedisScript<Long> claim = script(
                "return redis.call('SET',KEYS[1],ARGV[1],'NX','EX',ARGV[2]) and 1 or "
                        + "(redis.call('GET',KEYS[1])==ARGV[1] and 1 or 0)",
                Long.class);
        DefaultRedisScript<Long> clear = script(
                "if redis.call('GET',KEYS[1])==ARGV[1] then return redis.call('DEL',KEYS[1]) end return 0", Long.class);
        DefaultRedisScript<Long> clearQueue = script(
                "local v=redis.call('GET',KEYS[1]); if v and string.sub(v,1,6)=='QUEUE:' then "
                        + "return redis.call('DEL',KEYS[1]) end return 0",
                Long.class);
        return new LiveContextPort() {
            @Override
            public Optional<LiveContext> find(UUID accountId) {
                String raw = redis.opsForValue().get(RedisKeys.accountLiveContext(accountId));
                if (raw == null) {
                    return Optional.empty();
                }
                String[] parts = raw.split(":", 2);
                try {
                    return parts.length == 2
                            ? Optional.of(new LiveContext(Kind.valueOf(parts[0]), UUID.fromString(parts[1])))
                            : Optional.empty();
                } catch (RuntimeException ignored) {
                    return Optional.empty();
                }
            }

            @Override
            public boolean tryClaimQueue(UUID accountId, UUID membershipId) {
                return claim(accountId, RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId);
            }

            @Override
            public void clearQueue(UUID accountId, UUID membershipId) {
                clear(accountId, RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId);
            }

            @Override
            public void clearIfQueue(UUID accountId) {
                redis.execute(clearQueue, List.of(RedisKeys.accountLiveContext(accountId)));
            }

            @Override
            public boolean tryClaimReservation(UUID accountId, UUID matchId) {
                return claim(accountId, RedisKeys.LIVE_CONTEXT_KIND_RESERVATION, matchId);
            }

            @Override
            public void clearReservation(UUID accountId, UUID matchId) {
                clear(accountId, RedisKeys.LIVE_CONTEXT_KIND_RESERVATION, matchId);
            }

            private boolean claim(UUID accountId, String kind, UUID id) {
                Long result = redis.execute(
                        claim,
                        List.of(RedisKeys.accountLiveContext(accountId)),
                        RedisKeys.liveContextValue(kind, id),
                        Long.toString(LIVE_CONTEXT_TTL.toSeconds()));
                return Long.valueOf(1).equals(result);
            }

            private void clear(UUID accountId, String kind, UUID id) {
                redis.execute(
                        clear, List.of(RedisKeys.accountLiveContext(accountId)), RedisKeys.liveContextValue(kind, id));
            }
        };
    }

    private static boolean admit(StringRedisTemplate redis, String key, int maximum, Duration window) {
        DefaultRedisScript<Long> script = script(
                "local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('EXPIRE',KEYS[1],ARGV[1]) end; "
                        + "if n>tonumber(ARGV[2]) then return 0 end return 1",
                Long.class);
        Long result = redis.execute(script, List.of(key), Long.toString(window.toSeconds()), Integer.toString(maximum));
        return Long.valueOf(1).equals(result);
    }

    private static String rateKey(String action, UUID accountId) {
        return "rate:matchmaking:" + sha256(accountId.toString()).substring(0, 32) + ":" + action;
    }

    private static String cancelCooldownKey(UUID accountId) {
        return "cooldown:matchmaking:" + accountId + ":cancel";
    }

    private static String sha256(String value) {
        try {
            return java.util.HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static <T> DefaultRedisScript<T> script(String body, Class<T> resultType) {
        DefaultRedisScript<T> script = new DefaultRedisScript<>();
        script.setScriptText(body);
        script.setResultType(resultType);
        return script;
    }

    private static final class SpringRedisQueueCommands implements RedisQueueCommands {
        private static final DefaultRedisScript<Long> REMOVE = script(
                "if redis.call('HGET',KEYS[2],'membershipId')~=ARGV[2] then return 0 end; "
                        + "redis.call('ZREM',KEYS[1],ARGV[1]); redis.call('DEL',KEYS[2]); "
                        + "redis.call('SREM',KEYS[3],ARGV[1]); if redis.call('GET',KEYS[4])=='QUEUE:'..ARGV[2] "
                        + "then redis.call('DEL',KEYS[4]) end; return 1",
                Long.class);
        private static final DefaultRedisScript<Long> REFRESH = script(
                "if redis.call('HGET',KEYS[1],'membershipId')~=ARGV[1] then return 0 end; "
                        + "if redis.call('GET',KEYS[3])~='QUEUE:'..ARGV[1] then return 0 end; "
                        + "redis.call('HSET',KEYS[1],'heartbeatAt',ARGV[2]); redis.call('EXPIRE',KEYS[1],ARGV[3]); "
                        + "redis.call('EXPIRE',KEYS[3],ARGV[5]); redis.call('SADD',KEYS[2],ARGV[4]); return 1",
                Long.class);

        private final StringRedisTemplate redis;

        private SpringRedisQueueCommands(StringRedisTemplate redis) {
            this.redis = redis;
        }

        @Override
        public void enqueueAtomic(
                String partitionKey,
                double score,
                String account,
                String memberKey,
                Map<String, String> fields,
                Duration memberTtl,
                String idemKey,
                String membershipId,
                Duration idemTtl,
                String index) {
            List<String> args = new ArrayList<>();
            args.add(Double.toString(score));
            args.add(account);
            List<String> flat = new ArrayList<>();
            fields.forEach((key, value) -> {
                flat.add(key);
                flat.add(value);
            });
            args.add(Integer.toString(flat.size()));
            args.add(Long.toString(memberTtl.toSeconds()));
            args.add(membershipId);
            args.add(Long.toString(idemTtl.toSeconds()));
            args.add(Long.toString(LIVE_CONTEXT_TTL.toSeconds()));
            args.addAll(flat);
            DefaultRedisScript<Long> corrected = script(
                    "local expected='QUEUE:'..ARGV[5]; local live=redis.call('GET',KEYS[5]); "
                            + "if live and live~=expected then return 0 end; "
                            + "redis.call('SET',KEYS[5],expected,'EX',ARGV[7]); "
                            + "redis.call('ZADD',KEYS[1],ARGV[1],ARGV[2]); "
                            + "for i=8,#ARGV,2 do redis.call('HSET',KEYS[2],ARGV[i],ARGV[i+1]) end; "
                            + "redis.call('EXPIRE',KEYS[2],ARGV[4]); redis.call('SET',KEYS[3],ARGV[5],'EX',ARGV[6]); "
                            + "redis.call('SADD',KEYS[4],ARGV[2]); return 1",
                    Long.class);
            Long result = redis.execute(
                    corrected,
                    List.of(partitionKey, memberKey, idemKey, index, "account-live-context:" + account),
                    args.toArray());
            if (!Long.valueOf(1).equals(result)) {
                throw new RedisScriptException("LIVE_CONTEXT_CONFLICT");
            }
        }

        @Override
        public boolean removeAtomic(String partition, String account, String memberKey, String expected, String index) {
            return Long.valueOf(1)
                    .equals(redis.execute(
                            REMOVE,
                            List.of(partition, memberKey, index, "account-live-context:" + account),
                            account,
                            expected));
        }

        @Override
        public boolean refreshAtomic(
                String memberKey, String expected, String heartbeat, Duration ttl, String index, String account) {
            return Long.valueOf(1)
                    .equals(redis.execute(
                            REFRESH,
                            List.of(memberKey, index, "account-live-context:" + account),
                            expected,
                            heartbeat,
                            Long.toString(ttl.toSeconds()),
                            account,
                            Long.toString(LIVE_CONTEXT_TTL.toSeconds())));
        }

        @Override
        public void zAdd(String key, double score, String member) {
            redis.opsForZSet().add(key, member, score);
        }

        @Override
        public boolean zRem(String key, String member) {
            return Boolean.TRUE.equals(redis.opsForZSet().remove(key, member) > 0);
        }

        @Override
        public long zCard(String key) {
            Long n = redis.opsForZSet().zCard(key);
            return n == null ? 0 : n;
        }

        @Override
        public Optional<Double> zScore(String key, String member) {
            return Optional.ofNullable(redis.opsForZSet().score(key, member));
        }

        @Override
        public List<String> zRangeByScore(String key, double min, double max, int limit) {
            Set<String> values = redis.opsForZSet().rangeByScore(key, min, Math.nextDown(max), 0, limit);
            return values == null ? List.of() : List.copyOf(values);
        }

        @Override
        public void hSet(String key, Map<String, String> fields) {
            redis.opsForHash().putAll(key, fields);
        }

        @Override
        public Map<String, String> hGetAll(String key) {
            Map<Object, Object> raw = redis.opsForHash().entries(key);
            Map<String, String> out = new LinkedHashMap<>();
            raw.forEach((k, v) -> out.put(String.valueOf(k), String.valueOf(v)));
            return out;
        }

        @Override
        public boolean del(String key) {
            return Boolean.TRUE.equals(redis.delete(key));
        }

        @Override
        public void expire(String key, Duration ttl) {
            redis.expire(key, ttl);
        }

        @Override
        public Optional<String> get(String key) {
            return Optional.ofNullable(redis.opsForValue().get(key));
        }

        @Override
        public void set(String key, String value, Duration ttl) {
            redis.opsForValue().set(key, value, ttl);
        }

        @Override
        public boolean sAdd(String key, String member) {
            Long n = redis.opsForSet().add(key, member);
            return n != null && n > 0;
        }

        @Override
        public boolean sRem(String key, String member) {
            Long n = redis.opsForSet().remove(key, member);
            return n != null && n > 0;
        }

        @Override
        public Set<String> sMembers(String key) {
            Set<String> s = redis.opsForSet().members(key);
            return s == null ? Set.of() : Set.copyOf(s);
        }

        @Override
        public long sCard(String key) {
            Long n = redis.opsForSet().size(key);
            return n == null ? 0 : n;
        }
    }

    private static final class SpringRedisScriptExecutor implements RedisScriptExecutor {
        private final StringRedisTemplate redis;

        private SpringRedisScriptExecutor(StringRedisTemplate redis) {
            this.redis = redis;
        }

        @Override
        public String scriptLoad(String body) {
            return redis.execute((RedisCallback<String>)
                    connection -> connection.scriptingCommands().scriptLoad(bytes(body)));
        }

        @Override
        public Object evalSha(String sha, List<String> keys, List<String> args) {
            return execute(true, sha, keys, args);
        }

        @Override
        public Object eval(String body, List<String> keys, List<String> args) {
            return execute(false, body, keys, args);
        }

        private Object execute(boolean sha, String script, List<String> keys, List<String> args) {
            byte[][] values = new byte[keys.size() + args.size()][];
            int i = 0;
            for (String key : keys) values[i++] = bytes(key);
            for (String arg : args) values[i++] = bytes(arg);
            try {
                Object raw = redis.execute((RedisCallback<Object>) connection -> sha
                        ? connection.scriptingCommands().evalSha(script, ReturnType.MULTI, keys.size(), values)
                        : connection.scriptingCommands().eval(bytes(script), ReturnType.MULTI, keys.size(), values));
                return decode(raw);
            } catch (RuntimeException ex) {
                throw new RedisScriptException(ex.getMessage(), ex);
            }
        }

        private static Object decode(Object value) {
            if (value instanceof byte[] bytes) return new String(bytes, StandardCharsets.UTF_8);
            if (value instanceof List<?> list)
                return list.stream().map(SpringRedisScriptExecutor::decode).toList();
            return value;
        }

        private static byte[] bytes(String value) {
            return value.getBytes(StandardCharsets.UTF_8);
        }
    }
}
