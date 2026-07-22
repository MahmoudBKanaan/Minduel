package com.minduel.matchmaking.infrastructure.redis;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * In-memory Redis double that evaluates the atomic-reserve semantics under a global lock (mirroring
 * Redis single-threaded script execution). Used by concurrent reservation tests without a server.
 */
public final class InMemoryAtomicReservationRedis implements RedisScriptExecutor {
    private final ReentrantLock lock = new ReentrantLock();
    private final Map<String, String> loadedScripts = new ConcurrentHashMap<>();
    private final Map<String, Double> zsetScores = new HashMap<>();
    private final Map<String, Map<String, String>> hashes = new HashMap<>();
    private final Map<String, String> strings = new HashMap<>();
    private final Set<String> reservedAccounts = ConcurrentHashMap.newKeySet();
    private final List<ReservationRecord> reservations = new ArrayList<>();

    public record ReservationRecord(String matchId, String accountA, String accountB) {}

    public void seedQueueMember(
            String queueKey,
            String accountId,
            String memberKey,
            String liveKey,
            String liveValue,
            String eligibilityKey,
            String eligibilityValue) {
        lock.lock();
        try {
            zsetScores.put(queueKey + "\0" + accountId, (double) System.currentTimeMillis());
            hashes.computeIfAbsent(memberKey, k -> new HashMap<>()).put("partition", queueKey);
            strings.put(liveKey, liveValue);
            strings.put(eligibilityKey, eligibilityValue);
        } finally {
            lock.unlock();
        }
    }

    public List<ReservationRecord> reservations() {
        lock.lock();
        try {
            return List.copyOf(reservations);
        } finally {
            lock.unlock();
        }
    }

    public Set<String> reservedAccountsSnapshot() {
        return Set.copyOf(reservedAccounts);
    }

    @Override
    public String scriptLoad(String scriptBody) {
        String sha = AtomicReservationScript.sha1Hex(scriptBody);
        loadedScripts.put(sha, scriptBody);
        return sha;
    }

    @Override
    public Object evalSha(String sha1, List<String> keys, List<String> args) {
        String body = loadedScripts.get(sha1);
        if (body == null) {
            throw new RedisScriptException("NOSCRIPT No matching script. Please use EVAL.");
        }
        return eval(body, keys, args);
    }

    @Override
    public Object eval(String scriptBody, List<String> keys, List<String> args) {
        Objects.requireNonNull(scriptBody, "scriptBody");
        // Atomic evaluation under one lock — equivalent to Redis Lua atomicity.
        lock.lock();
        try {
            return evaluateAtomicReserve(keys, args);
        } finally {
            lock.unlock();
        }
    }

    private Object evaluateAtomicReserve(List<String> keys, List<String> args) {
        if (keys.size() < 7 || args.size() < 12) {
            throw new RedisScriptException("INVALID_ARGS");
        }
        String queueKey = keys.get(0);
        String memberAKey = keys.get(1);
        String memberBKey = keys.get(2);
        String liveAKey = keys.get(3);
        String liveBKey = keys.get(4);
        String reservationKey = keys.get(5);
        String eligibilityKey = keys.get(6);

        String accountA = args.get(0);
        String accountB = args.get(1);
        String expectedPartition = args.get(2);
        String expectedLiveA = args.get(3);
        String expectedLiveB = args.get(4);
        String expectedEligibility = args.get(5);
        String matchId = args.get(6);
        String leaseVersion = args.get(7);
        String decisions = args.get(11);
        long reservationTtl = Long.parseLong(args.get(9));
        long liveTtl = Long.parseLong(args.get(10));

        if (accountA.equals(accountB) || reservationTtl <= 0 || liveTtl <= 0 || matchId.isBlank()) {
            throw new RedisScriptException("INVALID_ARGS");
        }
        if (hashes.containsKey(reservationKey) || strings.containsKey(reservationKey)) {
            throw new RedisScriptException("RESERVATION_EXISTS");
        }
        if (!zsetScores.containsKey(queueKey + "\0" + accountA)
                || !zsetScores.containsKey(queueKey + "\0" + accountB)) {
            throw new RedisScriptException("NOT_IN_QUEUE");
        }
        Map<String, String> memA = hashes.get(memberAKey);
        Map<String, String> memB = hashes.get(memberBKey);
        String partA = memA == null ? null : memA.get("partition");
        String partB = memB == null ? null : memB.get("partition");
        if (!expectedPartition.equals(partA)
                || !expectedPartition.equals(partB)
                || !queueKey.equals(partA)
                || !queueKey.equals(partB)) {
            throw new RedisScriptException("PARTITION_MISMATCH");
        }
        if (!expectedLiveA.equals(strings.get(liveAKey))
                || !expectedLiveB.equals(strings.get(liveBKey))) {
            throw new RedisScriptException("LIVE_CONTEXT_MISMATCH");
        }
        if (!expectedEligibility.equals(strings.get(eligibilityKey))) {
            throw new RedisScriptException("ELIGIBILITY_FAILED");
        }
        if (reservedAccounts.contains(accountA) || reservedAccounts.contains(accountB)) {
            // Extra safety for concurrent pairings: account already held by another reservation.
            throw new RedisScriptException("NOT_IN_QUEUE");
        }

        zsetScores.remove(queueKey + "\0" + accountA);
        zsetScores.remove(queueKey + "\0" + accountB);
        hashes.remove(memberAKey);
        hashes.remove(memberBKey);

        Map<String, String> reservation = new HashMap<>();
        reservation.put("accounts", accountA + "," + accountB);
        reservation.put("leaseVersion", leaseVersion);
        reservation.put("expiry", args.get(8));
        reservation.put("decisions", decisions);
        hashes.put(reservationKey, reservation);

        String live = "RESERVATION:" + matchId;
        strings.put(liveAKey, live);
        strings.put(liveBKey, live);

        reservedAccounts.add(accountA);
        reservedAccounts.add(accountB);
        reservations.add(new ReservationRecord(matchId, accountA, accountB));

        return List.of("OK", matchId, leaseVersion);
    }
}
