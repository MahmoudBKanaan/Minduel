package com.minduel.common.idempotency;

import com.minduel.common.error.DomainException;
import com.minduel.common.error.ErrorCode;
import com.minduel.common.idempotency.IdempotencyStore.IdempotentRecord;
import com.minduel.common.idempotency.IdempotencyStore.ReserveResult;
import com.minduel.common.idempotency.IdempotencyStore.ReserveStatus;
import com.minduel.common.redis.RedisKeys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Executes a state-changing operation at most once per account/operation/idempotency-key (KB
 * §23.4): hashes the canonical request, reserves the key, runs the supplier once, persists a safe
 * response reference, and returns the original response on duplicates.
 */
public final class IdempotencyService {
    private final IdempotencyStore store;

    public IdempotencyService(IdempotencyStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    /**
     * Runs {@code action} under idempotency protection.
     *
     * @param accountId authenticated account
     * @param operation stable operation name (e.g. {@code submit-peer-score})
     * @param idempotencyKey client or transport idempotency key segment
     * @param canonicalRequestBody canonical UTF-8 bytes of the request used for hashing
     * @param action produces a {@link SafeResponse} on first execution
     */
    public SafeResponse execute(
            UUID accountId,
            String operation,
            String idempotencyKey,
            byte[] canonicalRequestBody,
            Supplier<SafeResponse> action) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        Objects.requireNonNull(canonicalRequestBody, "canonicalRequestBody");
        Objects.requireNonNull(action, "action");

        String requestHash = hashCanonicalRequest(canonicalRequestBody);
        String storageKey = RedisKeys.idempotency(accountId, operation, idempotencyKey);

        ReserveResult reserve = store.tryReserve(storageKey, requestHash);
        if (reserve.status() == ReserveStatus.REPLAY) {
            return toSafeResponse(reserve.existing());
        }
        if (reserve.status() == ReserveStatus.IN_PROGRESS) {
            throw new DomainException(
                    ErrorCode.DUPLICATE_COMMAND,
                    java.util.Map.of("operation", operation, "state", "in_progress"));
        }
        if (reserve.status() == ReserveStatus.CONFLICT) {
            throw new DomainException(
                    ErrorCode.VALIDATION_FAILED,
                    java.util.Map.of("operation", operation, "field", "idempotencyKey"));
        }

        SafeResponse response;
        try {
            response = Objects.requireNonNull(action.get(), "action returned null");
        } catch (RuntimeException ex) {
            // Roll back the incomplete reservation so a retry may re-execute. Never persist exception text.
            store.release(storageKey, requestHash);
            throw ex;
        }

        store.complete(
                storageKey,
                requestHash,
                response.responseCode(),
                response.responsePayloadReference());
        return response;
    }

    /** Forces TTL expiry of an idempotency key (tests / admin recovery). */
    public void expire(UUID accountId, String operation, String idempotencyKey) {
        store.expire(RedisKeys.idempotency(accountId, operation, idempotencyKey));
    }

    /** SHA-256 hex digest of the canonical request body (UTF-8). */
    public static String hashCanonicalRequest(byte[] canonicalRequestBody) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(canonicalRequestBody);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public static String hashCanonicalRequest(String canonicalUtf8) {
        return hashCanonicalRequest(canonicalUtf8.getBytes(StandardCharsets.UTF_8));
    }

    private static SafeResponse toSafeResponse(IdempotentRecord record) {
        if (record == null || !record.complete() || record.responseCode() == null) {
            throw new DomainException(
                    ErrorCode.DUPLICATE_COMMAND, java.util.Map.of("state", "incomplete"));
        }
        return new SafeResponse(record.responseCode(), record.responsePayloadReference());
    }

    /**
     * Safe response envelope persisted under the idempotency key. Payload bodies are stored by
     * reference only (never embed secrets in the reference string).
     */
    public record SafeResponse(int responseCode, String responsePayloadReference) {
        public SafeResponse {
            if (responseCode < 100 || responseCode > 599) {
                throw new IllegalArgumentException("responseCode out of HTTP range");
            }
            Objects.requireNonNull(responsePayloadReference, "responsePayloadReference");
            if (responsePayloadReference.isBlank() || responsePayloadReference.length() > 256) {
                throw new IllegalArgumentException("responsePayloadReference length invalid");
            }
            String lower = responsePayloadReference.toLowerCase();
            if (lower.contains("password") || lower.contains("token") || lower.contains("@")) {
                throw new IllegalArgumentException(
                        "responsePayloadReference must not embed private raw values");
            }
        }
    }
}
