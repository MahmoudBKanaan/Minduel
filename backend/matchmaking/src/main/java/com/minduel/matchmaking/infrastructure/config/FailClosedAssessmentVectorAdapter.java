package com.minduel.matchmaking.infrastructure.config;

import com.minduel.matchmaking.application.port.AssessmentVectorPort;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * Default commercial {@link AssessmentVectorPort}: production catalogue gate fail-closed; personal
 * vector completeness optional via injectable predicate (assessment module wiring).
 *
 * <p>When no personal-vector bean is wired, accounts never appear complete — safe for commercial
 * boot before assessment integration is fully connected.
 */
@Component
@ConditionalOnMissingBean(AssessmentVectorPort.class)
public class FailClosedAssessmentVectorAdapter implements AssessmentVectorPort {
    private final ConfigBackedAssessmentCatalogueGate catalogueGate;
    private final Predicate<UUID> completeEligibleVector;

    @Autowired
    public FailClosedAssessmentVectorAdapter(ConfigBackedAssessmentCatalogueGate catalogueGate) {
        this(catalogueGate, accountId -> false);
    }

    public FailClosedAssessmentVectorAdapter(
            ConfigBackedAssessmentCatalogueGate catalogueGate, Predicate<UUID> completeEligibleVector) {
        this.catalogueGate = Objects.requireNonNull(catalogueGate, "catalogueGate");
        this.completeEligibleVector = Objects.requireNonNull(completeEligibleVector, "completeEligibleVector");
    }

    @Override
    public boolean hasCompleteEligibleVector(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        return completeEligibleVector.test(accountId);
    }

    @Override
    public boolean hasProductionApprovedAssessmentAndVectorVersion() {
        return catalogueGate.hasProductionApprovedAssessmentAndVectorVersion();
    }
}
