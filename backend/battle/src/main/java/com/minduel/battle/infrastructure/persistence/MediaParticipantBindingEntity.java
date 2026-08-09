package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

@Entity
@IdClass(MediaParticipantBindingEntity.Key.class)
@Table(name = "media_participant_binding", schema = "minduel")
class MediaParticipantBindingEntity {
    @Id
    @Column(name = "battle_id", nullable = false, updatable = false)
    private UUID battleId;

    @Id
    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "seat", nullable = false, updatable = false, length = 1)
    private String seat;

    @Column(name = "participant_identity", nullable = false, updatable = false, unique = true, length = 64)
    private String participantIdentity;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected MediaParticipantBindingEntity() {}

    MediaParticipantBindingEntity(
            UUID battleId, UUID accountId, String seat, String participantIdentity, Instant createdAt) {
        this.battleId = battleId;
        this.accountId = accountId;
        this.seat = seat;
        this.participantIdentity = participantIdentity;
        this.createdAt = createdAt;
    }

    UUID battleId() {
        return battleId;
    }

    UUID accountId() {
        return accountId;
    }

    String seat() {
        return seat;
    }

    String participantIdentity() {
        return participantIdentity;
    }

    Instant createdAt() {
        return createdAt;
    }

    void revoke(Instant at) {
        revokedAt = at;
    }

    void authorize() {
        revokedAt = null;
    }

    record Key(UUID battleId, UUID accountId) implements Serializable {}
}
