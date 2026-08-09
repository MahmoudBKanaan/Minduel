package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.application.media.MediaBindingStore;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaMediaBindingStore implements MediaBindingStore {
    private final SpringDataMediaRoomBindingRepository rooms;
    private final SpringDataMediaParticipantBindingRepository participants;
    private final Clock clock;

    JpaMediaBindingStore(
            SpringDataMediaRoomBindingRepository rooms,
            SpringDataMediaParticipantBindingRepository participants,
            Clock clock) {
        this.rooms = rooms;
        this.participants = participants;
        this.clock = clock;
    }

    @Override
    @Transactional
    public RoomBinding roomForBattle(UUID battleId) {
        return rooms.findById(battleId).map(JpaMediaBindingStore::room).orElseGet(() -> createRoom(battleId));
    }

    @Override
    @Transactional
    public ParticipantBinding participantForBattle(UUID battleId, UUID accountId, String seat) {
        roomForBattle(battleId);
        Optional<MediaParticipantBindingEntity> existing = participants.findByBattleIdAndAccountId(battleId, accountId);
        if (existing.isPresent()) {
            MediaParticipantBindingEntity binding = existing.orElseThrow();
            if (!seat.equals(binding.seat())) {
                throw new IllegalStateException("media participant seat binding changed");
            }
            return participant(binding);
        }
        try {
            return participant(participants.saveAndFlush(
                    new MediaParticipantBindingEntity(battleId, accountId, seat, opaque("mp_"), clock.instant())));
        } catch (DataIntegrityViolationException race) {
            return participants
                    .findByBattleIdAndAccountId(battleId, accountId)
                    .map(JpaMediaBindingStore::participant)
                    .orElseThrow(() -> race);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RoomBinding> findRoom(UUID battleId) {
        return rooms.findById(battleId).map(JpaMediaBindingStore::room);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RoomBinding> findRoomByName(String roomName) {
        return rooms.findByRoomName(roomName).map(JpaMediaBindingStore::room);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ParticipantBinding> findParticipant(UUID battleId, UUID accountId) {
        return participants.findByBattleIdAndAccountId(battleId, accountId).map(JpaMediaBindingStore::participant);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ParticipantBinding> findParticipantByIdentity(String participantIdentity) {
        return participants.findByParticipantIdentity(participantIdentity).map(JpaMediaBindingStore::participant);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RoomBinding> findRoomsForActiveBattles() {
        return rooms.findOpenForActiveBattles().stream()
                .map(JpaMediaBindingStore::room)
                .toList();
    }

    @Override
    @Transactional
    public void markParticipantRevoked(UUID battleId, UUID accountId, Instant revokedAt) {
        participants.findByBattleIdAndAccountId(battleId, accountId).ifPresent(binding -> binding.revoke(revokedAt));
    }

    @Override
    @Transactional
    public void markParticipantAuthorized(UUID battleId, UUID accountId) {
        participants
                .findByBattleIdAndAccountId(battleId, accountId)
                .ifPresent(MediaParticipantBindingEntity::authorize);
    }

    @Override
    @Transactional
    public void markRoomClosed(UUID battleId, Instant closedAt) {
        rooms.findById(battleId).ifPresent(binding -> binding.close(closedAt));
    }

    private RoomBinding createRoom(UUID battleId) {
        try {
            return room(rooms.saveAndFlush(new MediaRoomBindingEntity(battleId, opaque("mr_"), clock.instant())));
        } catch (DataIntegrityViolationException race) {
            return rooms.findById(battleId).map(JpaMediaBindingStore::room).orElseThrow(() -> race);
        }
    }

    private static RoomBinding room(MediaRoomBindingEntity entity) {
        return new RoomBinding(entity.battleId(), entity.roomName(), entity.createdAt());
    }

    private static ParticipantBinding participant(MediaParticipantBindingEntity entity) {
        return new ParticipantBinding(
                entity.battleId(), entity.accountId(), entity.seat(), entity.participantIdentity(), entity.createdAt());
    }

    private static String opaque(String prefix) {
        return prefix + UUID.randomUUID().toString().replace("-", "");
    }
}
