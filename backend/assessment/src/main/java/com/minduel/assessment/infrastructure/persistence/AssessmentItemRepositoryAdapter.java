package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentItemRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AssessmentItemRepositoryAdapter implements AssessmentItemRepository {
    private final SpringDataAssessmentItemRepository items;

    AssessmentItemRepositoryAdapter(SpringDataAssessmentItemRepository items) {
        this.items = items;
    }

    @Override
    @Transactional
    public AssessmentItem create(AssessmentItem item) {
        return toDomain(items.saveAndFlush(new AssessmentItemEntity(
                item.id(),
                item.assessmentVersionId(),
                item.stableKey(),
                item.ordinal(),
                item.reverseKey(),
                item.itemQuality(),
                item.lifecycle())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssessmentItem> findByVersionAndStableKey(UUID assessmentVersionId, String stableKey) {
        return items.findByAssessmentVersionIdAndStableKey(assessmentVersionId, stableKey)
                .map(AssessmentItemRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssessmentItem> findByVersionOrdered(UUID assessmentVersionId) {
        return items.findByAssessmentVersionIdOrderByOrdinalAsc(assessmentVersionId).stream()
                .map(AssessmentItemRepositoryAdapter::toDomain)
                .toList();
    }

    private static AssessmentItem toDomain(AssessmentItemEntity entity) {
        return AssessmentItem.metadata(
                entity.getId(),
                entity.getAssessmentVersionId(),
                entity.getStableKey(),
                entity.getOrdinal(),
                entity.isReverseKey(),
                entity.getItemQuality(),
                entity.getLifecycle());
    }
}
