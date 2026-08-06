package com.minduel.catalogue.application;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ContentPublicationValidatorTest {
    @Test
    void acceptsCompleteCommercialRightsEvidence() {
        assertDoesNotThrow(
                () -> ContentPublicationValidator.requirePublishable(new ContentPublicationValidator.Evidence(
                        "source:editorial-42",
                        "licence:commercial-42",
                        "LICENSED",
                        "APPROVED",
                        UUID.randomUUID(),
                        UUID.randomUUID())));
    }

    @Test
    void rejectsMissingOrSelfReviewedRightsEvidence() {
        UUID author = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> ContentPublicationValidator.requirePublishable(new ContentPublicationValidator.Evidence(
                        "", "licence", "LICENSED", "APPROVED", author, UUID.randomUUID())));
        assertThrows(
                IllegalArgumentException.class,
                () -> ContentPublicationValidator.requirePublishable(new ContentPublicationValidator.Evidence(
                        "source", "licence", "LICENSED", "APPROVED", author, author)));
        assertThrows(
                IllegalArgumentException.class,
                () -> ContentPublicationValidator.requirePublishable(new ContentPublicationValidator.Evidence(
                        "source", "licence", "UNKNOWN", "PERSONAL_ONLY", author, UUID.randomUUID())));
    }
}
