package com.minduel.matchmaking.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Fail-closed commercial catalogue flag for random matching (ticket 2394).
 *
 * <p>Until a production-approved ACP-1 / vector version is published and this property is set true
 * by controlled configuration (or a future catalogue query replaces it), commercial random matching
 * remains blocked. Candidate status in {@code assessment-policy.json} must never set this true.
 */
@Component
public class ConfigBackedAssessmentCatalogueGate {

    private final boolean productionApproved;

    public ConfigBackedAssessmentCatalogueGate(
            @Value("${minduel.assessment.production-approved-for-commercial-matching:false}")
                    boolean productionApproved) {
        this.productionApproved = productionApproved;
    }

    public boolean hasProductionApprovedAssessmentAndVectorVersion() {
        return productionApproved;
    }
}
