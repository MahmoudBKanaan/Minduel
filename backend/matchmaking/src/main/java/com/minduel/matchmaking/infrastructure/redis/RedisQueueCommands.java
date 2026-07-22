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
