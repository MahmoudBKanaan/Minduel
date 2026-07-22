package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.domain.BattleParticipant;
import com.minduel.battle.domain.BattleParticipantRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class BattleParticipantRepositoryAdapter implements BattleParticipantRepository {
    private final SpringDataBattleParticipantRepository participants;

    BattleParticipantRepositoryAdapter(SpringDataBattleParticipantRepository participants) {
        this.participants = participants;
    }

    @Override
    @Transactional
    public BattleParticipant assignSeat(BattleParticipant participant) {
        return toDomain(participants.saveAndFlush(new BattleParticipantEntity(
                participant.id(),
                participant.battleId(),
                participant.accountId(),
                participant.seat(),
                participant.publicAliasSnapshot(),
                participant.avatarSnapshot(),
                participant.connected(),
                participant.joinedAt(),
                participant.leftAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BattleParticipant> findByBattleAndAccount(UUID battleId, UUID accountId) {
        return participants
                .findByBattleIdAndAccountId(battleId, accountId)
                .map(BattleParticipantRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BattleParticipant> findBattleParticipants(UUID battleId) {
        return participants.findByBattleIdOrderBySeatAsc(battleId).stream()
                .map(BattleParticipantRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean changeConnection(UUID participantId, boolean expectedConnected, boolean connected) {
        return participants.changeConnectionIfCurrent(participantId, expectedConnected, connected) == 1;
    }

    @Override
    @Transactional
    public boolean markLeft(UUID participantId, boolean expectedConnected, Instant leftAt) {
        return participants.markLeftIfCurrent(participantId, expectedConnected, leftAt) == 1;
    }

    private static BattleParticipant toDomain(BattleParticipantEntity entity) {
        return new BattleParticipant(
                entity.getId(),
                entity.getBattleId(),
                entity.getAccountId(),
                entity.getSeat(),
                entity.getPublicAliasSnapshot(),
                entity.getAvatarSnapshot(),
                entity.isConnected(),
                entity.getJoinedAt(),
                entity.getLeftAt());
    }
}
