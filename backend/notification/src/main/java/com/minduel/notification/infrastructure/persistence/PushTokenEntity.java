package com.minduel.notification.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/** Internal encrypted push credential row; never return this entity from an API. */
@Entity
@Table(name = "push_token", schema = "minduel")
public class PushTokenEntity implements Persistable<UUID> {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "device_id", nullable = false, updatable = false)
    private UUID deviceId;

    @Column(name = "provider", nullable = false, updatable = false, length = 20)
    private String provider;

    @Column(name = "token_ciphertext", nullable = false, updatable = false)
    private byte[] tokenCiphertext;

    @Column(name = "token_lookup_hash", nullable = false, updatable = false)
    private byte[] tokenLookupHash;

    @Column(name = "app_version", nullable = false, length = 40)
    private String appVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt;

    @Column(name = "invalidated_at")
    private Instant invalidatedAt;

    protected PushTokenEntity() {}

    public PushTokenEntity(
            UUID id,
            UUID accountId,
            UUID deviceId,
            String provider,
            byte[] tokenCiphertext,
            byte[] tokenLookupHash,
            String appVersion,
            Instant createdAt,
            Instant lastUsedAt,
            Instant invalidatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.deviceId = Objects.requireNonNull(deviceId, "deviceId");
        this.provider = Objects.requireNonNull(provider, "provider");
        this.tokenCiphertext = requireBytes(tokenCiphertext, "tokenCiphertext");
        this.tokenLookupHash = requireBytes(tokenLookupHash, "tokenLookupHash");
        this.appVersion = Objects.requireNonNull(appVersion, "appVersion");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.lastUsedAt = Objects.requireNonNull(lastUsedAt, "lastUsedAt");
        this.invalidatedAt = invalidatedAt;
        if (appVersion.isBlank() || appVersion.length() > 40) {
            throw new IllegalArgumentException("appVersion must contain 1..40 characters");
        }
        if (lastUsedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("lastUsedAt cannot precede createdAt");
        }
        if (invalidatedAt != null && invalidatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("invalidatedAt cannot precede createdAt");
        }
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return true;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getDeviceId() {
        return deviceId;
    }

    public String getProvider() {
        return provider;
    }

    public byte[] getTokenCiphertext() {
        return copy(tokenCiphertext);
    }

    public byte[] getTokenLookupHash() {
        return copy(tokenLookupHash);
    }

    public String getAppVersion() {
        return appVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getInvalidatedAt() {
        return invalidatedAt;
    }

    private static byte[] requireBytes(byte[] value, String name) {
        byte[] required = Objects.requireNonNull(value, name);
        if (required.length == 0) {
            throw new IllegalArgumentException(name + " must not be empty");
        }
        return copy(required);
    }

    private static byte[] copy(byte[] value) {
        return Arrays.copyOf(value, value.length);
    }
}
