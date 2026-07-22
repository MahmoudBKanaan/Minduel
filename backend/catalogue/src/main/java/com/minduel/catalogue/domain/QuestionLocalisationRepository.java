package com.minduel.catalogue.domain;

import java.util.Optional;
import java.util.UUID;

public interface QuestionLocalisationRepository {
    QuestionLocalisation create(QuestionLocalisation localisation);

    Optional<QuestionLocalisation> findByVersion(UUID questionVersionId);
}
