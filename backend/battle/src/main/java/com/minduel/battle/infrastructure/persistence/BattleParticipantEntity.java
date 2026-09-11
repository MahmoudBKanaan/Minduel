package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Internal participant seat and public snapshot; never return this entity from an API. */
@Entity
@Table(name = "battle_participant", schema = "minduel")
public class BattleParticipantEntity {
    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "battle_id", nullable = false, updatable = false)
    private UUID battleId;

    @Column(name = "account_id", nullable = false, updatable = false)
    private UUID accountId;

    @Column(name = "seat", nullable = false, updatable = false, length = 1, columnDefinition = "char(1)")
    @JdbcTypeCode(SqlTypes.CHAR)
    private String seat;

    @Column(name = "public_alias_snapshot", nullable = false, updatable = false, length = 120)
    private String publicAliasSnapshot;

    @Column(name = "avatar_snapshot", nullable = false, updatable = false)
    private UUID avatarSnapshot;

    @Column(name = "connected", nullable = false)
    private boolean connected;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    protected BattleParticipantEntity() {}

    public BattleParticipantEntity(
            UUID id,
            UUID battleId,
            UUID accountId,
            String seat,
            String publicAliasSnapshot,
            UUID avatarSnapshot,
            boolean connected,
            Instant joinedAt,
            Instant leftAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.battleId = Objects.requireNonNull(battleId, "battleId");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.seat = Objects.requireNonNull(seat, "seat");
        this.publicAliasSnapshot = Objects.requireNonNull(publicAliasSnapshot, "publicAliasSnapshot");
        this.avatarSnapshot = Objects.requireNonNull(avatarSnapshot, "avatarSnapshot");
        this.connected = connected;
        this.joinedAt = Objects.requireNonNull(joinedAt, "joinedAt");
        this.leftAt = leftAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBattleId() {
        return battleId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getSeat() {
        return seat;
    }

    public String getPublicAliasSnapshot() {
        return publicAliasSnapshot;
    }

    public UUID getAvatarSnapshot() {
        return avatarSnapshot;
    }

    public boolean isConnected() {
        return connected;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }

    public Instant getLeftAt() {
        return leftAt;
    }
}
