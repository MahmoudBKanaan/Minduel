package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.CompetitionVector;
import com.minduel.catalogue.domain.CompetitionVectorRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class CompetitionVectorRepositoryAdapter implements CompetitionVectorRepository {
    private final SpringDataCompetitionVectorRepository vectors;

    CompetitionVectorRepositoryAdapter(SpringDataCompetitionVectorRepository vectors) {
        this.vectors = vectors;
    }

    @Override
    @Transactional
    public CompetitionVector create(CompetitionVector vector) {
        CompetitionVectorEntity entity = new CompetitionVectorEntity(
                vector.competitionVersionId(), vector.values(), vector.algorithmVersion());
        return toDomain(vectors.saveAndFlush(entity));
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
