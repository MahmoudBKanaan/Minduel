package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.Competition;
import com.minduel.catalogue.domain.CompetitionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CompetitionRepositoryAdapter implements CompetitionRepository {
    private final SpringDataCompetitionRepository competitions;

    CompetitionRepositoryAdapter(SpringDataCompetitionRepository competitions) {
        this.competitions = competitions;
    }

    @Override
    @Transactional
    public Competition create(Competition competition) {
        return toDomain(competitions.saveAndFlush(new CompetitionEntity(
                competition.id(), competition.stableKey(), competition.createdAt(), competition.retiredAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Competition> findByStableKey(String stableKey) {
        return competitions.findByStableKey(stableKey).map(CompetitionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Competition> findActive() {
        return competitions.findByRetiredAtIsNullOrderByCreatedAtDesc().stream()
                .map(CompetitionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean retire(UUID id, Instant retiredAt) {
        return competitions.retireIfActive(id, retiredAt) == 1;
    }

    private static Competition toDomain(CompetitionEntity entity) {
        return new Competition(
                entity.getId(), entity.getStableKey(), entity.getCreatedAt(), entity.getRetiredAt());
    }
}
