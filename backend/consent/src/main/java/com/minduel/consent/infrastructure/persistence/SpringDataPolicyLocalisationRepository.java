package com.minduel.consent.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Internal localisation persistence mechanism; domain callers use PolicyLocalisationRepository. */
interface SpringDataPolicyLocalisationRepository extends Repository<PolicyLocalisationEntity, UUID> {
    PolicyLocalisationEntity saveAndFlush(PolicyLocalisationEntity localisation);

    Optional<PolicyLocalisationEntity> findByPolicyDocumentIdAndLanguage(UUID policyDocumentId, String language);

    List<PolicyLocalisationEntity> findByPolicyDocumentIdOrderByLanguageAsc(UUID policyDocumentId);
}
