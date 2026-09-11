package com.minduel.testsupport.fakes;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Fake Secret Manager for tests (ticket 2170).
 *
 * <p>Stores versioned secret payloads in memory. Production Secret Manager is never contacted.
 */
public final class FakeSecretManagerAdapter extends AbstractFakeAdapter {
    private final ConcurrentMap<String, byte[]> secrets = new ConcurrentHashMap<>();

    public FakeSecretManagerAdapter() {
        super("fake-secret-manager");
        secrets.put(
                "projects/test/secrets/jwt-signing/versions/1", "test-only-jwt-hmac".getBytes(StandardCharsets.UTF_8));
    }

    public void put(String secretVersionName, byte[] payload) {
        Objects.requireNonNull(secretVersionName, "secretVersionName");
        Objects.requireNonNull(payload, "payload");
        secrets.put(secretVersionName, payload.clone());
        record("put");
    }

    public byte[] access(String secretVersionName) {
        Objects.requireNonNull(secretVersionName, "secretVersionName");
        enforceSuccessPath("access");
        byte[] value = secrets.get(secretVersionName);
        if (value == null) {
            throw new FakeAdapterException(name(), FailureMode.NOT_FOUND, "secret not found: " + secretVersionName);
        }
        return value.clone();
    }

    public Optional<String> accessUtf8(String secretVersionName) {
        try {
            return Optional.of(new String(access(secretVersionName), StandardCharsets.UTF_8));
        } catch (FakeAdapterException e) {
            if (e.mode() == FailureMode.NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    protected void clearAdapterState() {
        secrets.clear();
        secrets.put(
                "projects/test/secrets/jwt-signing/versions/1", "test-only-jwt-hmac".getBytes(StandardCharsets.UTF_8));
    }
}
