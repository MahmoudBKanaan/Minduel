package com.minduel.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Magic-link persistence model containing encrypted or hashed private data only. */
@Entity
@Table(name = "magic_link", schema = "minduel")
public class MagicLinkEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "email_lookup_hash", nullable = false, updatable = false)
    private byte[] emailLookupHash;

    @Column(name = "email_ciphertext", nullable = false, updatable = false)
    private byte[] emailCiphertext;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private byte[] tokenHash;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "redeemed_at")
    private Instant redeemedAt;

    @Column(name = "request_ip_hash", nullable = false, updatable = false)
    private byte[] requestIpHash;

    @Column(name = "language", nullable = false, updatable = false, length = 2, columnDefinition = "char(2)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String language;

    protected MagicLinkEntity() {}

    public MagicLinkEntity(
            UUID id,
            byte[] emailLookupHash,
            byte[] emailCiphertext,
            byte[] tokenHash,
            Instant requestedAt,
            Instant expiresAt,
            byte[] requestIpHash,
            String language) {
        this.id = Objects.requireNonNull(id, "id");
        this.emailLookupHash = requireBytes(emailLookupHash, "emailLookupHash");
        this.emailCiphertext = requireBytes(emailCiphertext, "emailCiphertext");
        this.tokenHash = requireBytes(tokenHash, "tokenHash");
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.requestIpHash = requireBytes(requestIpHash, "requestIpHash");
        this.language = requireLanguage(language);
        if (!expiresAt.isAfter(requestedAt)) {
            throw new IllegalArgumentException("expiresAt must be after requestedAt");
        }
    }

    public UUID getId() {
        return id;
    }

    public byte[] getEmailLookupHash() {
        return copy(emailLookupHash);
    }

    public byte[] getEmailCiphertext() {
        return copy(emailCiphertext);
    }

    public byte[] getTokenHash() {
        return copy(tokenHash);
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRedeemedAt() {
        return redeemedAt;
    }

    public byte[] getRequestIpHash() {
        return copy(requestIpHash);
    }

    public String getLanguage() {
        return language;
    }

    public void redeem(Instant at) {
        Instant required = Objects.requireNonNull(at, "at");
        if (required.isBefore(requestedAt) || required.isAfter(expiresAt)) {
            throw new IllegalArgumentException("redemption must occur during the validity window");
        }
        if (redeemedAt != null) {
            throw new IllegalStateException("magic link is already redeemed");
        }
        redeemedAt = required;
    }

    private static byte[] requireBytes(byte[] value, String name) {
        byte[] required = Objects.requireNonNull(value, name);
        if (required.length == 0) {
            throw new IllegalArgumentException(name + " must not be empty");
        }
        return copy(required);
    }

    private static String requireLanguage(String value) {
        if (!"en".equals(value) && !"ar".equals(value)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        return value;
    }

    private static byte[] copy(byte[] value) {
        return Arrays.copyOf(value, value.length);
    }
}
