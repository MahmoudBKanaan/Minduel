package com.minduel.matchmaking.infrastructure.redis;

import com.minduel.common.redis.RedisKeys;
import com.minduel.matchmaking.application.QueueMembership;
import com.minduel.matchmaking.application.port.QueueCleanupPort;
import com.minduel.matchmaking.application.port.QueueDepthPort;
import com.minduel.matchmaking.application.port.QueueMembershipPort;
import com.minduel.matchmaking.domain.QueuePartition;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Redis-backed queue membership (KB §23.4 / RedisKeys QUEUE + QUEUE_MEMBER).
 *
 * <p>Uses a sorted set per partition (score = join epoch millis) and a per-account hash for
 * membership metadata. Android never polls these keys — clients receive state only via authenticated
 * server APIs / push events; heartbeats refresh TTL server-side.
 */
@Repository
public class RedisQueueRepository implements QueueMembershipPort, QueueCleanupPort, QueueDepthPort {
    public static final Duration MEMBERSHIP_TTL = RedisKeys.QUEUE_MEMBER_TTL;
    public static final Duration JOIN_IDEMPOTENCY_TTL = RedisKeys.IDEMPOTENCY_TTL;

    /** Secondary index of accounts currently present in any queue (cleanup / global depth). */
    public static final String QUEUE_ACCOUNTS_INDEX = "queue-accounts";

    public static final String FIELD_PARTITION = RedisKeys.QUEUE_MEMBER_FIELD_PARTITION;
    public static final String FIELD_MEMBERSHIP_ID = RedisKeys.QUEUE_MEMBER_FIELD_MEMBERSHIP_ID;
    public static final String FIELD_JOINED_AT = RedisKeys.QUEUE_MEMBER_FIELD_JOINED_AT;
    public static final String FIELD_HEARTBEAT_AT = RedisKeys.QUEUE_MEMBER_FIELD_HEARTBEAT_AT;
    public static final String FIELD_IDEMPOTENCY_KEY = "idempotencyKey";
    public static final String FIELD_SESSION_ID = "sessionId";

    private final RedisQueueCommands redis;
    private final Duration membershipTtl;
    private final Duration idempotencyTtl;

    @org.springframework.beans.factory.annotation.Autowired
    public RedisQueueRepository(RedisQueueCommands redis) {
        this(redis, MEMBERSHIP_TTL, JOIN_IDEMPOTENCY_TTL);
    }

    public RedisQueueRepository(RedisQueueCommands redis, Duration membershipTtl, Duration idempotencyTtl) {
        this.redis = Objects.requireNonNull(redis, "redis");
        this.membershipTtl = Objects.requireNonNull(membershipTtl, "membershipTtl");
        this.idempotencyTtl = Objects.requireNonNull(idempotencyTtl, "idempotencyTtl");
        if (membershipTtl.isZero() || membershipTtl.isNegative()) {
            throw new IllegalArgumentException("membershipTtl must be positive");
        }
    }

    @Override
    public Optional<QueueMembership> findByAccount(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        return readMembership(accountId);
    }

    @Override
    public Optional<QueueMembership> findByIdempotency(UUID accountId, String idempotencyKey) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        String ref = redis.get(idempotencyKey(accountId, idempotencyKey)).orElse(null);
        if (ref == null || ref.isBlank()) {
            return Optional.empty();
        }
        UUID membershipId;
        try {
            membershipId = UUID.fromString(ref);
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
        return readMembership(accountId).filter(m -> m.membershipId().equals(membershipId));
    }

    @Override
    public QueueMembership enqueue(
            UUID membershipId,
            UUID accountId,
            QueuePartition partition,
            Instant joinedAt,
            String idempotencyKey,
            UUID sessionId) {
        Objects.requireNonNull(membershipId, "membershipId");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(partition, "partition");
        Objects.requireNonNull(joinedAt, "joinedAt");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");

        String account = accountId.toString();
        String partitionKey = partition.key();
        long joinMillis = joinedAt.toEpochMilli();

        redis.zAdd(partitionKey, joinMillis, account);

        Map<String, String> fields = new HashMap<>();
        fields.put(FIELD_PARTITION, partitionKey);
        fields.put(FIELD_MEMBERSHIP_ID, membershipId.toString());
        fields.put(FIELD_JOINED_AT, Instant.ofEpochMilli(joinMillis).toString());
        fields.put(FIELD_HEARTBEAT_AT, Instant.ofEpochMilli(joinMillis).toString());
        fields.put(FIELD_IDEMPOTENCY_KEY, idempotencyKey);
        if (sessionId != null) {
            fields.put(FIELD_SESSION_ID, sessionId.toString());
        }
        String memberKey = RedisKeys.queueMember(accountId);
        redis.hSet(memberKey, fields);
        redis.expire(memberKey, membershipTtl);

        redis.set(idempotencyKey(accountId, idempotencyKey), membershipId.toString(), idempotencyTtl);
        redis.sAdd(QUEUE_ACCOUNTS_INDEX, account);

        return new QueueMembership(membershipId, accountId, partition, joinedAt, joinedAt, idempotencyKey, sessionId);
    }

    @Override
    public Optional<QueueMembership> removeByAccount(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        Optional<QueueMembership> existing = readMembership(accountId);
        if (existing.isEmpty()) {
            redis.sRem(QUEUE_ACCOUNTS_INDEX, accountId.toString());
            return Optional.empty();
        }
        QueueMembership membership = existing.get();
        redis.zRem(membership.partition().key(), accountId.toString());
        redis.del(RedisKeys.queueMember(accountId));
        redis.sRem(QUEUE_ACCOUNTS_INDEX, accountId.toString());
        return Optional.of(membership);
    }

    @Override
    public boolean refreshTtl(UUID accountId, UUID expectedMembershipId, Instant heartbeatAt) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(expectedMembershipId, "expectedMembershipId");
        Objects.requireNonNull(heartbeatAt, "heartbeatAt");

        Optional<QueueMembership> current = readMembership(accountId);
        if (current.isEmpty() || !current.get().membershipId().equals(expectedMembershipId)) {
            return false;
        }
        QueueMembership m = current.get();
        Map<String, String> fields = new HashMap<>();
        fields.put(FIELD_PARTITION, m.partition().key());
        fields.put(FIELD_MEMBERSHIP_ID, m.membershipId().toString());
        fields.put(FIELD_JOINED_AT, m.joinedAt().toString());
        fields.put(FIELD_HEARTBEAT_AT, heartbeatAt.toString());
        fields.put(FIELD_IDEMPOTENCY_KEY, m.idempotencyKey());
        if (m.sessionId() != null) {
            fields.put(FIELD_SESSION_ID, m.sessionId().toString());
        }
        String memberKey = RedisKeys.queueMember(accountId);
        redis.hSet(memberKey, fields);
        redis.expire(memberKey, membershipTtl);
        // Keep zset membership; score remains original join time for waiting fairness.
        redis.sAdd(QUEUE_ACCOUNTS_INDEX, accountId.toString());
        return true;
    }

    @Override
    public long globalQueueDepth() {
        return redis.sCard(QUEUE_ACCOUNTS_INDEX);
    }

    @Override
    public long partitionDepth(String partitionKey) {
        Objects.requireNonNull(partitionKey, "partitionKey");
        return redis.zCard(partitionKey);
    }

    @Override
    public List<StaleMembership> listStaleMemberships(Instant heartbeatBefore, int limit) {
        Objects.requireNonNull(heartbeatBefore, "heartbeatBefore");
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive");
        }
        List<StaleMembership> stale = new ArrayList<>();
        for (String accountStr : redis.sMembers(QUEUE_ACCOUNTS_INDEX)) {
            if (stale.size() >= limit) {
                break;
            }
            UUID accountId;
            try {
                accountId = UUID.fromString(accountStr);
            } catch (IllegalArgumentException ex) {
                continue;
            }
            Map<String, String> hash = redis.hGetAll(RedisKeys.queueMember(accountId));
            if (hash == null || hash.isEmpty()) {
                // Hash expired/missing while still indexed — prefer live-context membership id when present.
                UUID orphanMembershipId = readQueueLiveContext(accountId)
                        .map(LiveContextRef::membershipId)
                        .orElse(new UUID(0L, 0L));
                stale.add(new StaleMembership(accountId, orphanMembershipId, "", Instant.EPOCH));
                continue;
            }
            try {
                UUID membershipId = UUID.fromString(hash.get(FIELD_MEMBERSHIP_ID));
                String partition = hash.getOrDefault(FIELD_PARTITION, "");
                Instant heartbeat = Instant.parse(hash.get(FIELD_HEARTBEAT_AT));
                if (heartbeat.isBefore(heartbeatBefore)) {
                    stale.add(new StaleMembership(accountId, membershipId, partition, heartbeat));
                }
            } catch (RuntimeException ignored) {
                // Corrupt hash — eligible for removal via remove with zero membership if needed.
            }
        }
        return List.copyOf(stale);
    }

    @Override
    public boolean removeStaleMembership(UUID accountId, UUID membershipId) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(membershipId, "membershipId");

        Map<String, String> hash = redis.hGetAll(RedisKeys.queueMember(accountId));
        if (hash == null || hash.isEmpty()) {
            // Membership hash gone — drop index; orphan QUEUE live-context is cleared by the job
            // using listOrphanQueueLiveContexts / clearOrphanQueueLiveContext.
            boolean removed = redis.sRem(QUEUE_ACCOUNTS_INDEX, accountId.toString());
            // If we still know a real membership id, attempt zset cleanup is not possible without
            // partition; return true so the job continues to orphan live-context clearing.
            return removed
                    || membershipId.getMostSignificantBits() != 0L
                    || membershipId.getLeastSignificantBits() != 0L;
        }
        String storedId = hash.get(FIELD_MEMBERSHIP_ID);
        if (storedId == null) {
            redis.del(RedisKeys.queueMember(accountId));
            redis.sRem(QUEUE_ACCOUNTS_INDEX, accountId.toString());
            return true;
        }
        // Sentinel zero UUID is only valid when the hash was already missing (handled above).
        if (membershipId.getLeastSignificantBits() == 0L && membershipId.getMostSignificantBits() == 0L) {
            return false;
        }
        if (!storedId.equals(membershipId.toString())) {
            return false;
        }
        String partition = hash.get(FIELD_PARTITION);
        if (partition != null && !partition.isBlank()) {
            redis.zRem(partition, accountId.toString());
        }
        redis.del(RedisKeys.queueMember(accountId));
        redis.sRem(QUEUE_ACCOUNTS_INDEX, accountId.toString());
        return true;
    }

    @Override
    public List<OrphanQueueLiveContext> listOrphanQueueLiveContexts(int limit) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive");
        }
        // Candidates: accounts that still have a QUEUE live context while membership hash is gone.
        // Index is approximate — scan accounts that are in live-context space via queue-accounts
        // plus a dedicated live-context scan set maintained on claim (optional). Here we re-check
        // every indexed account and also rely on cleanup after stale membership removal.
        List<OrphanQueueLiveContext> orphans = new ArrayList<>();
        Set<String> candidates = new LinkedHashSet<>(redis.sMembers(QUEUE_ACCOUNTS_INDEX));
        // Also scan membership-less accounts cannot be discovered without a live-context index;
        // RedisQueueRepository exposes live context via RedisKeys and expects the live-context port
        // adapter to register QUEUE accounts. For safety we only clear when membership is missing.
        for (String accountStr : candidates) {
            if (orphans.size() >= limit) {
                break;
            }
            UUID accountId;
            try {
                accountId = UUID.fromString(accountStr);
            } catch (IllegalArgumentException ex) {
                continue;
            }
            Optional<LiveContextRef> live = readQueueLiveContext(accountId);
            if (live.isEmpty()) {
                continue;
            }
            Map<String, String> hash = redis.hGetAll(RedisKeys.queueMember(accountId));
            if (hash == null || hash.isEmpty()) {
                orphans.add(new OrphanQueueLiveContext(accountId, live.get().membershipId()));
                continue;
            }
            String membershipId = hash.get(FIELD_MEMBERSHIP_ID);
            if (membershipId == null
                    || !membershipId.equals(live.get().membershipId().toString())) {
                orphans.add(new OrphanQueueLiveContext(accountId, live.get().membershipId()));
            }
        }
        return List.copyOf(orphans);
    }

    @Override
    public boolean clearOrphanQueueLiveContext(UUID accountId, UUID membershipId) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(membershipId, "membershipId");
        String key = RedisKeys.accountLiveContext(accountId);
        Optional<String> value = redis.get(key);
        if (value.isEmpty()) {
            return false;
        }
        String expected = RedisKeys.liveContextValue(RedisKeys.LIVE_CONTEXT_KIND_QUEUE, membershipId);
        if (!expected.equals(value.get())) {
            // Never clear RESERVATION / BATTLE or a different QUEUE membership.
            return false;
        }
        // Only clear when membership is absent or mismatched (orphan).
        Map<String, String> hash = redis.hGetAll(RedisKeys.queueMember(accountId));
        if (hash != null && !hash.isEmpty()) {
            String stored = hash.get(FIELD_MEMBERSHIP_ID);
            if (membershipId.toString().equals(stored)) {
                // Membership still present — not an orphan; refuse.
                return false;
            }
        }
        return redis.del(key);
    }

    private Optional<QueueMembership> readMembership(UUID accountId) {
        Map<String, String> hash = redis.hGetAll(RedisKeys.queueMember(accountId));
        if (hash == null || hash.isEmpty()) {
            return Optional.empty();
        }
        try {
            UUID membershipId = UUID.fromString(hash.get(FIELD_MEMBERSHIP_ID));
            QueuePartition partition = QueuePartition.parseKey(hash.get(FIELD_PARTITION));
            Instant joinedAt = Instant.parse(hash.get(FIELD_JOINED_AT));
            Instant heartbeatAt = Instant.parse(hash.get(FIELD_HEARTBEAT_AT));
            String idempotencyKey = hash.get(FIELD_IDEMPOTENCY_KEY);
            if (idempotencyKey == null || idempotencyKey.isBlank()) {
                return Optional.empty();
            }
            UUID sessionId = null;
            String sessionRaw = hash.get(FIELD_SESSION_ID);
            if (sessionRaw != null && !sessionRaw.isBlank()) {
                sessionId = UUID.fromString(sessionRaw);
            }
            return Optional.of(new QueueMembership(
                    membershipId, accountId, partition, joinedAt, heartbeatAt, idempotencyKey, sessionId));
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    private Optional<LiveContextRef> readQueueLiveContext(UUID accountId) {
        Optional<String> raw = redis.get(RedisKeys.accountLiveContext(accountId));
        if (raw.isEmpty()) {
            return Optional.empty();
        }
        String value = raw.get();
        String prefix = RedisKeys.LIVE_CONTEXT_KIND_QUEUE + ":";
        if (!value.startsWith(prefix)) {
            return Optional.empty();
        }
        try {
            return Optional.of(new LiveContextRef(UUID.fromString(value.substring(prefix.length()))));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    /**
     * Idempotency hash key. Built without {@link RedisKeys#idempotency} segment length limits so full
     * client keys (16–128) are preserved; never embeds private raw credentials.
     */
    static String idempotencyKey(UUID accountId, String idempotencyKey) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        return "idempotency:" + accountId + ":queue-join:" + idempotencyKey;
    }

    private record LiveContextRef(UUID membershipId) {}
}
