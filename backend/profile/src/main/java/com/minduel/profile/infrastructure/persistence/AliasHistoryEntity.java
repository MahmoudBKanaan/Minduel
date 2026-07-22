package com.minduel.profile.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Internal encrypted alias history; it must never be returned from an API. */
@Entity
@Immutable
@Table(name = "alias_history", schema = "minduel")
public class AliasHistoryEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "alias_ciphertext", nullable = false, updatable = false)
    private byte[] aliasCiphertext;

    @Column(name = "alias_lookup_hash", nullable = false, updatable = false)
    private byte[] aliasLookupHash;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    @Column(name = "reason", nullable = false, updatable = false, length = 40)
    private String reason;

    protected AliasHistoryEntity() {}

    public AliasHistoryEntity(
            UUID id,
            UUID accountId,
            byte[] aliasCiphertext,
            byte[] aliasLookupHash,
            Instant changedAt,
            String reason) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.aliasCiphertext = Arrays.copyOf(aliasCiphertext, aliasCiphertext.length);
        this.aliasLookupHash = Arrays.copyOf(aliasLookupHash, aliasLookupHash.length);
        this.changedAt = Objects.requireNonNull(changedAt, "changedAt");
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public byte[] getAliasCiphertext() {
        return Arrays.copyOf(aliasCiphertext, aliasCiphertext.length);
    }

    public byte[] getAliasLookupHash() {
        return Arrays.copyOf(aliasLookupHash, aliasLookupHash.length);
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public String getReason() {
        return reason;
    }
}
