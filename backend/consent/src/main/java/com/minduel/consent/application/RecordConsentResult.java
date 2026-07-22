package com.minduel.consent.application;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RecordConsentResult(
        UUID consentId, String consentType, RecordConsentCommand.Decision decision, OffsetDateTime effectiveAt) {}
