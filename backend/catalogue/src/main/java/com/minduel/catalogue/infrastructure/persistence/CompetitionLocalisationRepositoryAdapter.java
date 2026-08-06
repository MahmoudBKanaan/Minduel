package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CompetitionLocalisationRepositoryAdapter implements CompetitionLocalisationRepository {
    private final SpringDataCompetitionLocalisationRepository localisations;
    private final EntityManager entityManager;

    CompetitionLocalisationRepositoryAdapter(
            SpringDataCompetitionLocalisationRepository localisations, EntityManager entityManager) {
        this.localisations = localisations;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public CompetitionLocalisation create(CompetitionLocalisation localisation) {
        CompetitionLocalisationEntity entity = new CompetitionLocalisationEntity(
                localisation.competitionVersionId(),
                localisation.title(),
                localisation.description(),
                localisation.examples(),
                localisation.warnings());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompetitionLocalisation> findByVersion(UUID competitionVersionId) {
        return localisations
                .findByCompetitionVersionId(competitionVersionId)
                .map(CompetitionLocalisationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CompetitionLocalisation> search(String query, int limit) {
        if (query == null || query.isBlank() || query.length() > 100 || limit < 1 || limit > 100) {
            throw new IllegalArgumentException("search requires 1..100 characters and limit 1..100");
        }
        return localisations.search(query.trim(), limit).stream()
                .map(CompetitionLocalisationRepositoryAdapter::toDomain)
                .toList();
    }

    private static CompetitionLocalisation toDomain(CompetitionLocalisationEntity entity) {
        return new CompetitionLocalisation(
                entity.getCompetitionVersionId(),
                entity.getTitle(),
                entity.getDescription(),
                entity.getExamples(),
                entity.getWarnings());
    }
}
