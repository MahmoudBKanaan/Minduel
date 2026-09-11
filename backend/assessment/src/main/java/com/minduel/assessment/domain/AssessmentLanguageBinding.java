package com.minduel.assessment.domain;

import com.minduel.common.language.LanguageBoundEntityType;
import com.minduel.common.language.LanguageBoundRecord;
import com.minduel.common.language.LanguageCode;
import java.util.Objects;
import java.util.UUID;

/**
 * Single immutable language code for an assessment version (ticket 2326).
 * Arabic and English packs are separate governed versions, not runtime translations.
 */
public final class AssessmentLanguageBinding {
    private AssessmentLanguageBinding() {}

    public static LanguageBoundRecord bind(UUID assessmentVersionId, String language) {
        return LanguageBoundRecord.of(
                LanguageBoundEntityType.ASSESSMENT_VERSION,
                Objects.requireNonNull(assessmentVersionId, "assessmentVersionId"),
                language);
    }

    public static LanguageCode requireLanguage(String language) {
        return LanguageCode.parseExplicit(language);
    }
}
