package com.minduel.consent.api.model;

import jakarta.validation.constraints.AssertTrue;

/** Self-attested local adult gate. No date of birth is accepted or retained. */
public record RecordAdultEligibilityRequest(@AssertTrue boolean eligible) {}
