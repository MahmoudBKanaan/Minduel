package com.minduel.testsupport.fakes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for deterministic fake external adapters (ticket 2170). Does not call real providers. */
class FakeAdaptersTest {

    @Test
    void googleIdentityAcceptsPrefixedAssertionAndFailsOnTimeoutMode() {
        FakeGoogleIdentityAdapter google = new FakeGoogleIdentityAdapter();
        var subject = google.verify(FakeGoogleIdentityAdapter.assertionFor("user-1"), "nonce-abc");
        assertEquals(FakeGoogleIdentityAdapter.ISSUER, subject.issuer());
        assertEquals("user-1", subject.subject());

        google.setFailureMode(FailureMode.TIMEOUT);
        FakeAdapterException ex = assertThrows(
                FakeAdapterException.class, () -> google.verify(FakeGoogleIdentityAdapter.assertionFor("x"), "n"));
        assertEquals(FailureMode.TIMEOUT, ex.mode());
    }

    @Test
    void passkeyRequiresRegistrationAndOrigin() {
        FakePasskeyAdapter passkey = new FakePasskeyAdapter();
        passkey.register("cred-1");
        var verified = passkey.verify("cred-1", "{\"origin\":\"https://app.test\"}", "https://app.test");
        assertTrue(verified.subject().contains("cred-1"));

        passkey.setFailureMode(FailureMode.UNAVAILABLE);
        assertThrows(FakeAdapterException.class, () -> passkey.verify("cred-1", "o", "https://app.test"));
    }

    @Test
    void emailCapturesOutboundAndRejectsProdMarker() {
        FakeEmailAdapter email = new FakeEmailAdapter();
        email.sendMagicLink("user@example.test", "en", "tok", "nonce");
        assertEquals(1, email.sentMessages().size());
        assertThrows(FakeAdapterException.class, () -> email.send("a@minduel.prod", "en", "s", "b"));
    }

    @Test
    void fcmRecordsDeliveryAndRejectsInvalidToken() {
        FakeFcmAdapter fcm = new FakeFcmAdapter();
        String id = fcm.send("device-token-1", "collapse", Map.of("type", "magic"));
        assertTrue(id.startsWith("fcm-fake-"));
        assertEquals(1, fcm.deliveries().size());
        assertThrows(FakeAdapterException.class, () -> fcm.send("invalid-token", null, Map.of()));
    }

    @Test
    void kmsRoundTripsAndHonoursFailureMode() {
        FakeKmsAdapter kms = new FakeKmsAdapter();
        byte[] ct = kms.encrypt("test/default", "hello".getBytes(StandardCharsets.UTF_8));
        byte[] pt = kms.decrypt("test/default", ct);
        assertEquals("hello", new String(pt, StandardCharsets.UTF_8));

        kms.setFailureMode(FailureMode.RATE_LIMITED);
        FakeAdapterException ex =
                assertThrows(FakeAdapterException.class, () -> kms.encrypt("test/default", new byte[] {1}));
        assertEquals(FailureMode.RATE_LIMITED, ex.mode());
    }

    @Test
    void secretManagerAccessAndNotFound() {
        FakeSecretManagerAdapter secrets = new FakeSecretManagerAdapter();
        assertTrue(secrets.accessUtf8("projects/test/secrets/jwt-signing/versions/1")
                .isPresent());
        assertFalse(
                secrets.accessUtf8("projects/test/secrets/missing/versions/1").isPresent());
        secrets.setFailureMode(FailureMode.UNAUTHORIZED);
        assertThrows(FakeAdapterException.class, () -> secrets.access("projects/test/secrets/jwt-signing/versions/1"));
    }

    @Test
    void processorRecordsDeletionAndExport() {
        FakeProcessorAdapter processor = new FakeProcessorAdapter();
        UUID account = UUID.fromString("00000000-0000-4000-8000-000000000001");
        var del = processor.requestDeletion("livekit", account, "req-1");
        assertEquals("ACCEPTED", del.status());
        var exp = processor.requestExport("fcm", account, "req-2");
        assertEquals("ACCEPTED", exp.status());
        assertEquals(2, processor.operations().size());

        processor.setFailureMode(FailureMode.UNAVAILABLE);
        assertThrows(FakeAdapterException.class, () -> processor.requestDeletion("x", account, "r"));
    }

    @Test
    void allAdaptersExposeResetAndNoneModeByDefault() {
        AbstractFakeAdapter[] adapters = {
            new FakeGoogleIdentityAdapter(),
            new FakePasskeyAdapter(),
            new FakeEmailAdapter(),
            new FakeFcmAdapter(),
            new FakeKmsAdapter(),
            new FakeSecretManagerAdapter(),
            new FakeProcessorAdapter()
        };
        for (AbstractFakeAdapter adapter : adapters) {
            assertEquals(FailureMode.NONE, adapter.failureMode());
            adapter.setFailureMode(FailureMode.TIMEOUT);
            adapter.reset();
            assertEquals(FailureMode.NONE, adapter.failureMode());
            assertTrue(adapter.callLog().isEmpty());
        }
    }
}
