package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.CompetitionVector;
import com.minduel.catalogue.domain.CompetitionVectorRepository;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CompetitionVectorRepositoryAdapter implements CompetitionVectorRepository {
    private final SpringDataCompetitionVectorRepository vectors;
    private final EntityManager entityManager;

    CompetitionVectorRepositoryAdapter(SpringDataCompetitionVectorRepository vectors, EntityManager entityManager) {
        this.vectors = vectors;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public CompetitionVector create(CompetitionVector vector) {
        CompetitionVectorEntity entity =
                new CompetitionVectorEntity(vector.competitionVersionId(), vector.values(), vector.algorithmVersion());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompetitionVector> findByVersion(UUID competitionVersionId) {
        return vectors.findByCompetitionVersionId(competitionVersionId)
                .map(CompetitionVectorRepositoryAdapter::toDomain);
    }

    private static CompetitionVector toDomain(CompetitionVectorEntity entity) {
        return new CompetitionVector(
                entity.getCompetitionVersionId(), entity.getValues(), entity.getAlgorithmVersion());
    }
}
