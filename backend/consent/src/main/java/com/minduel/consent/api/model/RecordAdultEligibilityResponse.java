package com.minduel.consent.api.model;

import java.time.Instant;

public record RecordAdultEligibilityResponse(boolean eligible, String verificationMethod, Instant verifiedAt) {}
