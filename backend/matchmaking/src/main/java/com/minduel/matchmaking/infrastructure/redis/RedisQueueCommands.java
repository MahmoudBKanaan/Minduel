package com.minduel.matchmaking.infrastructure.redis;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Narrow Redis surface for queue membership coordination. Implementations may wrap Lettuce /
 * StringRedisTemplate or an in-memory test double.
 */
public interface RedisQueueCommands {
    /**
     * Atomically creates queue membership, its metadata/idempotency records, and cleanup index.
     * Production adapters must override this with a single Redis script; the default keeps small
     * in-memory test doubles source-compatible.
     */
    default void enqueueAtomic(
            String partitionKey,
            double score,
            String account,
            String memberKey,
            Map<String, String> fields,
            Duration membershipTtl,
            String idempotencyKey,
            String membershipId,
            Duration idempotencyTtl,
            String accountsIndex) {
        zAdd(partitionKey, score, account);
        hSet(memberKey, fields);
        expire(memberKey, membershipTtl);
        set(idempotencyKey, membershipId, idempotencyTtl);
        sAdd(accountsIndex, account);
    }

    /** Removes a membership only when its stored id still matches. */
    default boolean removeAtomic(
            String partitionKey, String account, String memberKey, String expectedMembershipId, String accountsIndex) {
        String stored = hGetAll(memberKey).get("membershipId");
        if (!expectedMembershipId.equals(stored)) {
            return false;
        }
        zRem(partitionKey, account);
        del(memberKey);
        sRem(accountsIndex, account);
        return true;
    }

    /** Refreshes heartbeat metadata and TTL only for the expected membership id. */
    default boolean refreshAtomic(
            String memberKey,
            String expectedMembershipId,
            String heartbeatAt,
            Duration membershipTtl,
            String accountsIndex,
            String account) {
        String stored = hGetAll(memberKey).get("membershipId");
        if (!expectedMembershipId.equals(stored)) {
            return false;
        }
        hSet(memberKey, Map.of("heartbeatAt", heartbeatAt));
        expire(memberKey, membershipTtl);
        sAdd(accountsIndex, account);
        return true;
    }

    void zAdd(String key, double score, String member);

    boolean zRem(String key, String member);

    long zCard(String key);

    Optional<Double> zScore(String key, String member);

    /** Members with score strictly less than {@code maxScoreExclusive}, up to {@code limit}. */
    List<String> zRangeByScore(String key, double minScoreInclusive, double maxScoreExclusive, int limit);

    void hSet(String key, Map<String, String> fields);

    Map<String, String> hGetAll(String key);

    boolean del(String key);

    void expire(String key, Duration ttl);

    Optional<String> get(String key);

    void set(String key, String value, Duration ttl);

    boolean sAdd(String key, String member);

    boolean sRem(String key, String member);

    Set<String> sMembers(String key);

    long sCard(String key);
}
