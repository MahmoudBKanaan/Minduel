package com.minduel.consent.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PolicyLocalisationRepository {
    PolicyLocalisation add(PolicyLocalisation localisation);

    Optional<PolicyLocalisation> findByDocumentAndLanguage(UUID policyDocumentId, String language);

    List<PolicyLocalisation> findByDocument(UUID policyDocumentId);
}
