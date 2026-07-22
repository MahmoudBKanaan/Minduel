package com.minduel.matchmaking.infrastructure.redis;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory {@link RedisQueueCommands} for unit tests (no network Redis). */
public final class InMemoryRedisQueueCommands implements RedisQueueCommands {
    private final Map<String, Map<String, Double>> zsets = new ConcurrentHashMap<>();
    private final Map<String, Map<String, String>> hashes = new ConcurrentHashMap<>();
    private final Map<String, String> strings = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> sets = new ConcurrentHashMap<>();
    private final Map<String, Instant> expiry = new ConcurrentHashMap<>();

    @Override
    public void zAdd(String key, double score, String member) {
        purgeIfExpired(key);
        zsets.computeIfAbsent(key, k -> new ConcurrentHashMap<>()).put(member, score);
    }

    @Override
    public boolean zRem(String key, String member) {
        purgeIfExpired(key);
        Map<String, Double> z = zsets.get(key);
        if (z == null) {
            return false;
        }
        return z.remove(member) != null;
    }

    @Override
    public long zCard(String key) {
        purgeIfExpired(key);
        Map<String, Double> z = zsets.get(key);
        return z == null ? 0L : z.size();
    }

    @Override
    public Optional<Double> zScore(String key, String member) {
        purgeIfExpired(key);
        Map<String, Double> z = zsets.get(key);
        if (z == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(z.get(member));
    }

    @Override
    public List<String> zRangeByScore(
            String key, double minScoreInclusive, double maxScoreExclusive, int limit) {
        purgeIfExpired(key);
        Map<String, Double> z = zsets.get(key);
        if (z == null || z.isEmpty()) {
            return List.of();
        }
        return z.entrySet().stream()
                .filter(e -> e.getValue() >= minScoreInclusive && e.getValue() < maxScoreExclusive)
                .sorted(Comparator.comparingDouble(Map.Entry::getValue))
                .limit(limit)
                .map(Map.Entry::getKey)
                .toList();
    }

    @Override
    public void hSet(String key, Map<String, String> fields) {
        purgeIfExpired(key);
        hashes.computeIfAbsent(key, k -> new ConcurrentHashMap<>()).putAll(fields);
    }

    @Override
    public Map<String, String> hGetAll(String key) {
        purgeIfExpired(key);
        Map<String, String> hash = hashes.get(key);
        return hash == null ? Map.of() : Map.copyOf(hash);
    }

    @Override
    public boolean del(String key) {
        boolean removed = false;
        removed |= zsets.remove(key) != null;
        removed |= hashes.remove(key) != null;
        removed |= strings.remove(key) != null;
        removed |= sets.remove(key) != null;
        expiry.remove(key);
        return removed;
    }

    @Override
    public void expire(String key, Duration ttl) {
        expiry.put(key, Instant.now().plus(ttl));
    }

    @Override
    public Optional<String> get(String key) {
        purgeIfExpired(key);
        return Optional.ofNullable(strings.get(key));
    }

    @Override
    public void set(String key, String value, Duration ttl) {
        strings.put(key, value);
        if (ttl != null) {
            expiry.put(key, Instant.now().plus(ttl));
        }
    }

    @Override
    public boolean sAdd(String key, String member) {
        purgeIfExpired(key);
        return sets.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(member);
    }

    @Override
    public boolean sRem(String key, String member) {
        purgeIfExpired(key);
        Set<String> set = sets.get(key);
        return set != null && set.remove(member);
    }

    @Override
    public Set<String> sMembers(String key) {
        purgeIfExpired(key);
        Set<String> set = sets.get(key);
        return set == null ? Set.of() : Set.copyOf(set);
    }

    @Override
    public long sCard(String key) {
        purgeIfExpired(key);
        Set<String> set = sets.get(key);
        return set == null ? 0L : set.size();
    }

    /** Forces a key to appear expired (tests). */
    void forceExpire(String key) {
        expiry.put(key, Instant.now().minusSeconds(1));
        purgeIfExpired(key);
    }

    private void purgeIfExpired(String key) {
        Instant at = expiry.get(key);
        if (at != null && !at.isAfter(Instant.now())) {
            zsets.remove(key);
            hashes.remove(key);
            strings.remove(key);
            sets.remove(key);
            expiry.remove(key);
        }
    }
}
