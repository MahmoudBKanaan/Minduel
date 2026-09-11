package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ConsistencyPairRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ConsistencyPairRepositoryAdapter implements ConsistencyPairRepository {
    private final SpringDataConsistencyPairRepository pairs;
    private final EntityManager entityManager;

    ConsistencyPairRepositoryAdapter(SpringDataConsistencyPairRepository pairs, EntityManager entityManager) {
        this.pairs = pairs;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public ConsistencyPair create(ConsistencyPair pair) {
        ConsistencyPairEntity entity = new ConsistencyPairEntity(
                pair.id(),
                pair.assessmentVersionId(),
                pair.firstItemId(),
                pair.secondItemId(),
                pair.relation(),
                pair.weight());
        entityManager.persist(entity);
        entityManager.flush();
        return toDomain(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsistencyPair> findByVersion(UUID assessmentVersionId) {
        return pairs.findByAssessmentVersionIdOrderByIdAsc(assessmentVersionId).stream()
                .map(ConsistencyPairRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsistencyPair> findByVersionAndItem(UUID assessmentVersionId, UUID assessmentItemId) {
        return pairs.findByVersionAndEitherItem(assessmentVersionId, assessmentItemId).stream()
                .map(ConsistencyPairRepositoryAdapter::toDomain)
                .toList();
    }

    private static ConsistencyPair toDomain(ConsistencyPairEntity entity) {
        return new ConsistencyPair(
                entity.getId(),
                entity.getAssessmentVersionId(),
                entity.getFirstItemId(),
                entity.getSecondItemId(),
                entity.getRelation(),
                entity.getWeight());
    }
}
