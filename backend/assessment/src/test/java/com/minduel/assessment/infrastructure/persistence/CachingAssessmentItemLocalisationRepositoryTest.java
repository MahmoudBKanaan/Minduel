package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minduel.assessment.domain.AssessmentItemLocalisation;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CachingAssessmentItemLocalisationRepositoryTest {
    @Test
    void batchesMissingRowsAndReusesPublishedLocalisations() {
        AssessmentItemLocalisationRepositoryAdapter delegate = mock(AssessmentItemLocalisationRepositoryAdapter.class);
        var repository = new CachingAssessmentItemLocalisationRepository(delegate);
        UUID itemA = UUID.randomUUID();
        UUID itemB = UUID.randomUUID();
        var localisationA = localisation(itemA, "en", "Question A");
        var localisationB = localisation(itemB, "en", "Question B");
        when(delegate.findByItemsAndLanguage(List.of(itemA, itemB), "en"))
                .thenReturn(List.of(localisationA, localisationB));

        assertThat(repository.findByItemsAndLanguage(List.of(itemA, itemB), "en"))
                .containsExactly(localisationA, localisationB);
        assertThat(repository.findByItemsAndLanguage(List.of(itemA, itemB), "en"))
                .containsExactly(localisationA, localisationB);

        verify(delegate, times(1)).findByItemsAndLanguage(List.of(itemA, itemB), "en");
    }

    private static AssessmentItemLocalisation localisation(UUID itemId, String language, String wording) {
        return new AssessmentItemLocalisation(
                UUID.randomUUID(), itemId, language, wording, "Yes", "No", "0".repeat(64), UUID.randomUUID());
    }
}
