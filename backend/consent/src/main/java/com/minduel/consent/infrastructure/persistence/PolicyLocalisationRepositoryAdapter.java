package com.minduel.consent.infrastructure.persistence;

import com.minduel.consent.domain.PolicyLocalisation;
import com.minduel.consent.domain.PolicyLocalisationRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class PolicyLocalisationRepositoryAdapter implements PolicyLocalisationRepository {
    private final SpringDataPolicyLocalisationRepository localisations;

    PolicyLocalisationRepositoryAdapter(SpringDataPolicyLocalisationRepository localisations) {
        this.localisations = localisations;
    }

    @Override
    @Transactional
    public PolicyLocalisation add(PolicyLocalisation localisation) {
        PolicyLocalisationEntity entity = new PolicyLocalisationEntity(
                localisation.id(),
                localisation.policyDocumentId(),
                localisation.language(),
                localisation.title(),
                localisation.body(),
                localisation.bodyHash());
        return toDomain(localisations.saveAndFlush(entity));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PolicyLocalisation> findByDocumentAndLanguage(UUID policyDocumentId, String language) {
        return localisations
                .findByPolicyDocumentIdAndLanguage(policyDocumentId, language)
                .map(PolicyLocalisationRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PolicyLocalisation> findByDocument(UUID policyDocumentId) {
        return localisations.findByPolicyDocumentIdOrderByLanguageAsc(policyDocumentId).stream()
                .map(PolicyLocalisationRepositoryAdapter::toDomain)
                .toList();
    }

    private static PolicyLocalisation toDomain(PolicyLocalisationEntity entity) {
        return new PolicyLocalisation(
                entity.getId(),
                entity.getPolicyDocumentId(),
                entity.getLanguage(),
                entity.getTitle(),
                entity.getBody(),
                entity.getBodyHash());
    }
}
