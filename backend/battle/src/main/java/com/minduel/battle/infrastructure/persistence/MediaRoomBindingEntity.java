package com.minduel.battle.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "media_room_binding", schema = "minduel")
class MediaRoomBindingEntity {
    @Id
    @Column(name = "battle_id", nullable = false, updatable = false)
    private UUID battleId;

    @Column(name = "room_name", nullable = false, updatable = false, unique = true, length = 64)
    private String roomName;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected MediaRoomBindingEntity() {}

    MediaRoomBindingEntity(UUID battleId, String roomName, Instant createdAt) {
        this.battleId = battleId;
        this.roomName = roomName;
        this.createdAt = createdAt;
    }

    UUID battleId() {
        return battleId;
    }

    String roomName() {
        return roomName;
    }

    Instant createdAt() {
        return createdAt;
    }

    void close(Instant at) {
        closedAt = at;
    }
}
