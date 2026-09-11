package com.minduel.matchmaking.infrastructure.redis;

import com.minduel.matchmaking.application.port.AtomicReservationCommand;
import com.minduel.matchmaking.application.port.AtomicReservationResult;
import com.minduel.matchmaking.application.port.AtomicReservationResultCode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Loads {@code atomic_reserve.lua}, prefers EVALSHA by script SHA-1, falls back to EVAL on NOSCRIPT,
 * and maps every documented result code (KB §11.6).
 */
public final class AtomicReservationScript {
    public static final String SCRIPT_RESOURCE = "/redis/atomic_reserve.lua";
    public static final int KEY_COUNT = 7;
    public static final int ARG_COUNT = 12;

    private final RedisScriptExecutor executor;
    private final String scriptBody;
    private final String scriptSha1;
    private final AtomicReference<String> loadedSha = new AtomicReference<>();

    public AtomicReservationScript(RedisScriptExecutor executor) {
        this(executor, loadClasspathScript());
    }

    public AtomicReservationScript(RedisScriptExecutor executor, String scriptBody) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.scriptBody = Objects.requireNonNull(scriptBody, "scriptBody");
        this.scriptSha1 = sha1Hex(scriptBody);
    }

    public String scriptSha1() {
        return scriptSha1;
    }

    public String scriptBody() {
        return scriptBody;
    }

    /** Ensures the script is loaded on the server and returns the SHA used for EVALSHA. */
    public String ensureLoaded() {
        String existing = loadedSha.get();
        if (existing != null) {
            return existing;
        }
        String sha = executor.scriptLoad(scriptBody);
        if (sha == null || sha.isBlank()) {
            sha = scriptSha1;
        }
        loadedSha.compareAndSet(null, sha);
        return loadedSha.get();
    }

    public AtomicReservationResult execute(AtomicReservationCommand command) {
        Objects.requireNonNull(command, "command");
        List<String> keys = List.of(
                command.queueKey(),
                command.queueMemberKeyA(),
                command.queueMemberKeyB(),
                command.liveContextKeyA(),
                command.liveContextKeyB(),
                command.reservationKey(),
                command.eligibilityKey());
        List<String> args = List.of(
                command.accountA().toString(),
                command.accountB().toString(),
                command.expectedPartition(),
                command.expectedLiveA(),
                command.expectedLiveB(),
                command.expectedEligibility(),
                command.matchId().toString(),
                command.leaseVersion(),
                Long.toString(command.expiryEpochMillis()),
                Long.toString(command.reservationTtl().toSeconds()),
                Long.toString(command.liveContextTtl().toSeconds()),
                command.decisions());
        if (keys.size() != KEY_COUNT || args.size() != ARG_COUNT) {
            return AtomicReservationResult.failure(AtomicReservationResultCode.INVALID_ARGS);
        }

        try {
            String sha = ensureLoaded();
            Object raw = executor.evalSha(sha, keys, args);
            return mapResult(raw);
        } catch (RedisScriptException ex) {
            if (ex.isNoScript()) {
                loadedSha.set(null);
                try {
                    Object raw = executor.eval(scriptBody, keys, args);
                    // Reload SHA for subsequent calls.
                    ensureLoaded();
                    return mapResult(raw);
                } catch (RedisScriptException retry) {
                    return mapFailure(retry);
                }
            }
            return mapFailure(ex);
        }
    }

    AtomicReservationResult mapResult(Object raw) {
        if (raw == null) {
            return AtomicReservationResult.failure(AtomicReservationResultCode.UNKNOWN);
        }
        if (raw instanceof List<?> list) {
            if (list.isEmpty()) {
                return AtomicReservationResult.failure(AtomicReservationResultCode.UNKNOWN);
            }
            String head = String.valueOf(list.get(0));
            AtomicReservationResultCode code = AtomicReservationResultCode.fromReply(head);
            if (code != AtomicReservationResultCode.OK) {
                return AtomicReservationResult.failure(code);
            }
            UUID matchId = list.size() > 1 ? parseUuid(list.get(1)) : null;
            String lease = list.size() > 2 ? String.valueOf(list.get(2)) : null;
            if (matchId == null) {
                return AtomicReservationResult.failure(AtomicReservationResultCode.UNKNOWN);
            }
            return AtomicReservationResult.success(matchId, lease);
        }
        String text = String.valueOf(raw);
        AtomicReservationResultCode code = AtomicReservationResultCode.fromReply(text);
        if (code == AtomicReservationResultCode.OK) {
            return AtomicReservationResult.failure(AtomicReservationResultCode.UNKNOWN);
        }
        return AtomicReservationResult.failure(code);
    }

    private AtomicReservationResult mapFailure(RedisScriptException ex) {
        AtomicReservationResultCode code = AtomicReservationResultCode.fromReply(ex.replyCode());
        if (code == AtomicReservationResultCode.UNKNOWN) {
            code = AtomicReservationResultCode.fromReply(ex.getMessage());
        }
        if (code == AtomicReservationResultCode.OK) {
            code = AtomicReservationResultCode.UNKNOWN;
        }
        return AtomicReservationResult.failure(code);
    }

    private static UUID parseUuid(Object value) {
        try {
            return UUID.fromString(String.valueOf(value));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String loadClasspathScript() {
        try (InputStream in = AtomicReservationScript.class.getResourceAsStream(SCRIPT_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing classpath resource " + SCRIPT_RESOURCE);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load " + SCRIPT_RESOURCE, ex);
        }
    }

    static String sha1Hex(String body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hash = digest.digest(body.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-1 unavailable", ex);
        }
    }
}
