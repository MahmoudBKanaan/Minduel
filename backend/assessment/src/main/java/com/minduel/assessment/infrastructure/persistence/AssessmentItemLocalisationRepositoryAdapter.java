package com.minduel.assessment.infrastructure.persistence;

import com.minduel.assessment.domain.AssessmentItemLocalisation;
import com.minduel.assessment.domain.AssessmentItemLocalisationRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AssessmentItemLocalisationRepositoryAdapter implements AssessmentItemLocalisationRepository {
    private final SpringDataAssessmentItemLocalisationRepository localisations;

    AssessmentItemLocalisationRepositoryAdapter(SpringDataAssessmentItemLocalisationRepository localisations) {
        this.localisations = localisations;
    }

    @Override
    @Transactional
    public AssessmentItemLocalisation create(AssessmentItemLocalisation localisation) {
        return toDomain(localisations.saveAndFlush(new AssessmentItemLocalisationEntity(
                localisation.id(),
                localisation.assessmentItemId(),
                localisation.language(),
                localisation.wording(),
                localisation.optionA(),
                localisation.optionB(),
                localisation.wordingHash(),
                localisation.reviewedBy())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AssessmentItemLocalisation> findByItemAndLanguage(UUID assessmentItemId, String language) {
        return localisations
                .findByAssessmentItemIdAndLanguage(assessmentItemId, language)
                .map(AssessmentItemLocalisationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssessmentItemLocalisation> findByItemsAndLanguage(
            List<UUID> assessmentItemIds, String language) {
        if (assessmentItemIds.isEmpty()) return List.of();
        return localisations.findByAssessmentItemIdInAndLanguage(assessmentItemIds, language).stream()
                .map(AssessmentItemLocalisationRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AssessmentItemLocalisation> findByItem(UUID assessmentItemId) {
        return localisations.findByAssessmentItemIdOrderByLanguageAsc(assessmentItemId).stream()
                .map(AssessmentItemLocalisationRepositoryAdapter::toDomain)
                .toList();
    }

    private static AssessmentItemLocalisation toDomain(AssessmentItemLocalisationEntity entity) {
        return new AssessmentItemLocalisation(
                entity.getId(),
                entity.getAssessmentItemId(),
                entity.getLanguage(),
                entity.getWording(),
                entity.getOptionA(),
                entity.getOptionB(),
                entity.getWordingHash(),
                entity.getReviewedBy());
    }
}
