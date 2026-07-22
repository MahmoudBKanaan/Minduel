package com.minduel.consent.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record RecordConsentResponse(
        UUID consentId, String consentType, Decision decision, OffsetDateTime effectiveAt) {
    public enum Decision {
        ACCEPT,
        WITHDRAW
    }
}
