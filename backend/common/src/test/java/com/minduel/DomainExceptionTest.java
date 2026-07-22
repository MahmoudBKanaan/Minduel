package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.error.DomainException;
import com.minduel.common.error.ErrorCode;
import com.minduel.common.id.UuidV7;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainExceptionTest {

    @Test
    void metadataAllowListDropsUnsafeKeysAndPrivateValues() {
        Map<String, String> raw = Map.of(
                "field", "score",
                "password", "secret",
                "token", "abc",
                "stackTrace", "boom",
                "email", "user@example.com",
                "retryAfterSeconds", "30",
                "operation", "submit-peer-score",
                "debug", "internal");

        DomainException ex = new DomainException(ErrorCode.VALIDATION_FAILED, raw);

        assertEquals(ErrorCode.VALIDATION_FAILED, ex.errorCode());
        assertTrue(ex.safeMetadata().containsKey("field"));
        assertTrue(ex.safeMetadata().containsKey("retryAfterSeconds"));
        assertTrue(ex.safeMetadata().containsKey("operation"));
        assertFalse(ex.safeMetadata().containsKey("password"));
        assertFalse(ex.safeMetadata().containsKey("token"));
        assertFalse(ex.safeMetadata().containsKey("stackTrace"));
        assertFalse(ex.safeMetadata().containsKey("email"));
        assertFalse(ex.safeMetadata().containsKey("debug"));
        // Values that look private are dropped even for allow-listed keys.
        DomainException privateValue =
                new DomainException(
                        ErrorCode.VALIDATION_FAILED, Map.of("field", "user@example.com"));
        assertTrue(privateValue.safeMetadata().isEmpty());
    }

    @Test
    void causeRedactionOmitsRawExceptionMessagesFromUserFacingSurfaces() {
        RuntimeException cause = new RuntimeException("SQLException: password=super-secret leaked");
        UUID correlationId = UuidV7.newId();
        DomainException ex = new DomainException(
                ErrorCode.DEPENDENCY_UNAVAILABLE,
                Map.of("resource", "database"),
                correlationId,
                cause);

        // Fixed safe message — not the cause text.
        assertEquals("domain.dependency_unavailable", ex.getMessage());
        assertFalse(ex.getMessage().contains("password"));
        assertFalse(ex.getMessage().contains("SQLException"));

        Map<String, Object> clientView = ex.clientSafeView();
        assertEquals(ErrorCode.DEPENDENCY_UNAVAILABLE.name(), clientView.get("code"));
        assertEquals(correlationId.toString(), clientView.get("correlationId"));
        assertFalse(clientView.toString().contains("super-secret"));
        assertFalse(clientView.toString().contains("SQLException"));
        assertFalse(clientView.containsKey("cause"));
        assertFalse(clientView.containsKey("message"));

        String log = ex.redactedLogDetail();
        assertTrue(log.contains(ErrorCode.DEPENDENCY_UNAVAILABLE.name()));
        assertTrue(log.contains("causeType=" + RuntimeException.class.getName()));
        assertFalse(log.contains("super-secret"));
        assertFalse(log.contains("password=super-secret"));
    }

    @Test
    void stackTraceIsSuppressedForDomainExceptionInstances() {
        DomainException ex = new DomainException(ErrorCode.QUEUE_CONFLICT);
        assertEquals(0, ex.getStackTrace().length);
    }

    @Test
    void onlyAllowListedKeysAreAccepted() {
        for (String key : DomainException.SAFE_METADATA_KEYS) {
            DomainException ex =
                    new DomainException(ErrorCode.VALIDATION_FAILED, Map.of(key, "ok-value"));
            assertTrue(ex.safeMetadata().containsKey(key), key);
        }
    }
}
