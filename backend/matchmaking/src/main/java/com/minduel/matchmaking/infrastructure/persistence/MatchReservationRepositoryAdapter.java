package com.minduel.matchmaking.infrastructure.persistence;

import com.minduel.matchmaking.domain.MatchReservation;
import com.minduel.matchmaking.domain.MatchReservationRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class MatchReservationRepositoryAdapter implements MatchReservationRepository {
    private final SpringDataMatchReservationRepository reservations;

    MatchReservationRepositoryAdapter(SpringDataMatchReservationRepository reservations) {
        this.reservations = reservations;
    }

    @Override
    @Transactional
    public MatchReservation reserve(MatchReservation reservation) {
        return toDomain(reservations.saveAndFlush(new MatchReservationEntity(
                reservation.id(),
                reservation.accountAId(),
                reservation.accountBId(),
                reservation.mode(),
                reservation.language(),
                reservation.competitionVersionId(),
                reservation.algorithmVersion(),
                reservation.scoreComponents(),
                reservation.leaseVersion(),
                reservation.reservedAt(),
                reservation.expiresAt(),
                reservation.state(),
                reservation.accountADecision(),
                reservation.accountBDecision())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MatchReservation> findById(UUID id) {
        return reservations.findById(id).map(MatchReservationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MatchReservation> findActiveForAccount(UUID accountId, Instant now) {
        return reservations.findActiveForAccount(accountId, now).map(MatchReservationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional
    public boolean recordDecision(
            UUID id, UUID accountId, String decision, long expectedLeaseVersion, Instant decidedAt) {
        return reservations.recordDecisionIfCurrent(id, accountId, decision, expectedLeaseVersion, decidedAt) == 1;
    }

    @Override
    @Transactional
    public int expireDue(Instant now) {
        return reservations.expireDue(now);
    }

    private static MatchReservation toDomain(MatchReservationEntity entity) {
        return new MatchReservation(
                entity.getId(),
                entity.getAccountAId(),
                entity.getAccountBId(),
                entity.getMode(),
                entity.getLanguage(),
                entity.getCompetitionVersionId(),
                entity.getAlgorithmVersion(),
                entity.getScoreComponents(),
                entity.getLeaseVersion(),
                entity.getReservedAt(),
                entity.getExpiresAt(),
                entity.getState(),
                entity.getAccountADecision(),
                entity.getAccountBDecision());
    }
}
