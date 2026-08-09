package com.minduel.battle.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface SpringDataMediaRoomBindingRepository extends Repository<MediaRoomBindingEntity, UUID> {
    Optional<MediaRoomBindingEntity> findById(UUID battleId);

    Optional<MediaRoomBindingEntity> findByRoomName(String roomName);

    MediaRoomBindingEntity saveAndFlush(MediaRoomBindingEntity binding);

    @Query(value = """
            SELECT binding.*
              FROM minduel.media_room_binding binding
              JOIN minduel.battle battle ON battle.id = binding.battle_id
             WHERE binding.closed_at IS NULL
               AND battle.state IN (
                   'CONNECTING_MEDIA', 'NEGOTIATING_COMPETITION', 'PREPARING_ROUNDS', 'ACTIVE', 'RECOVERING'
               )
            """, nativeQuery = true)
    List<MediaRoomBindingEntity> findOpenForActiveBattles();
}
