package com.minduel.consent.application;

import com.minduel.consent.domain.ConsentDecision;
import com.minduel.consent.domain.ConsentRecord;
import com.minduel.consent.domain.ConsentRecordRepository;
import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import com.minduel.consent.domain.PolicyType;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Tracks material mandatory policy supersessions that require reacceptance before live queue entry
 * (KB FR-003 / consent re-acceptance).
 */
@Service
public class PolicySupersessionService {
    private final PolicyDocumentRepository policies;
    private final ConsentRecordRepository consents;
    private final Clock clock;
    /** Global required version after a material mandatory publish (type → version). */
    private final ConcurrentHashMap<PolicyType, String> materialRequiredVersions = new ConcurrentHashMap<>();

    public PolicySupersessionService(PolicyDocumentRepository policies, ConsentRecordRepository consents, Clock clock) {
        this.policies = Objects.requireNonNull(policies, "policies");
        this.consents = Objects.requireNonNull(consents, "consents");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Marks a material change to a mandatory policy version. Accounts that have not accepted this
     * version (or later current published version) cannot enter the live queue.
     */
    public void markMaterialMandatoryChange(PolicyType policyType, String newVersion, Instant at) {
        Objects.requireNonNull(policyType, "policyType");
        Objects.requireNonNull(newVersion, "newVersion");
        Objects.requireNonNull(at, "at");
        if (!policyType.isMandatory()) {
            throw new IllegalArgumentException("only mandatory policy types can require reacceptance");
        }
        if (newVersion.isBlank()) {
            throw new IllegalArgumentException("newVersion must not be blank");
        }
        materialRequiredVersions.put(policyType, newVersion.strip());
    }

    /** Convenience when the published document is already available. */
    public void markMaterialMandatoryChange(PolicyDocument published) {
        Objects.requireNonNull(published, "published");
        PolicyType type = PolicyType.parse(published.policyType());
        if (!"PUBLISHED".equals(published.lifecycle())) {
            throw new IllegalArgumentException("document must be PUBLISHED");
        }
        markMaterialMandatoryChange(
                type, published.version(), published.effectiveAt().orElse(clock.instant()));
    }

    /** Clears reacceptance for a type after the account accepts the required version. */
    public void acknowledgeAcceptance(UUID accountId, PolicyType policyType, String acceptedVersion) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(policyType, "policyType");
        Objects.requireNonNull(acceptedVersion, "acceptedVersion");
        String required = materialRequiredVersions.get(policyType);
        if (required != null && required.equals(acceptedVersion)) {
            // Version-level global mark remains for other accounts; this account is cleared via consent.
            return;
        }
    }

    /**
     * @return true when any mandatory policy still requires reacceptance before live queue entry
     */
    public boolean requiresReacceptanceBeforeLiveQueue(UUID accountId) {
        return requiresReacceptanceBeforeLiveQueue(accountId, clock.instant());
    }

    public boolean requiresReacceptanceBeforeLiveQueue(UUID accountId, Instant at) {
        return !pendingMandatoryReacceptance(accountId, at).isEmpty();
    }

    /**
     * Mandatory policy types for which the account has not accepted the current (or material)
     * required version.
     */
    public Set<PolicyType> pendingMandatoryReacceptance(UUID accountId, Instant at) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(at, "at");
        Map<PolicyType, String> requiredVersions = requiredVersionsAt(at);
        EnumSet<PolicyType> pending = EnumSet.noneOf(PolicyType.class);
        for (Map.Entry<PolicyType, String> entry : requiredVersions.entrySet()) {
            PolicyType type = entry.getKey();
            String requiredVersion = entry.getValue();
            Optional<ConsentRecord> latest = consents.findLatest(accountId, type.name());
            if (latest.isEmpty()
                    || latest.get().consentDecision() != ConsentDecision.ACCEPT
                    || !acceptsRequiredVersion(latest.get(), type, requiredVersion)) {
                pending.add(type);
            }
        }
        return Set.copyOf(pending);
    }

    private Map<PolicyType, String> requiredVersionsAt(Instant at) {
        Map<PolicyType, String> required = new EnumMap<>(PolicyType.class);
        List<PolicyDocument> published = policies.findEffectivePublishedAt(at);
        Map<PolicyType, PolicyDocument> latestByType = new LinkedHashMap<>();
        for (PolicyDocument document : published) {
            Optional<PolicyType> type = PolicyType.tryParse(document.policyType());
            if (type.isEmpty() || !type.get().isMandatory()) {
                continue;
            }
            latestByType.putIfAbsent(type.get(), document);
        }
        for (PolicyType mandatory : PolicyType.mandatoryTypes()) {
            String material = materialRequiredVersions.get(mandatory);
            PolicyDocument latest = latestByType.get(mandatory);
            if (material != null) {
                required.put(mandatory, material);
            } else if (latest != null) {
                required.put(mandatory, latest.version());
            } else {
                // No published mandatory policy — treat as outstanding reacceptance (fail closed).
                required.put(mandatory, "");
            }
        }
        return required;
    }

    private boolean acceptsRequiredVersion(ConsentRecord latest, PolicyType type, String requiredVersion) {
        if (requiredVersion == null || requiredVersion.isBlank()) {
            return false;
        }
        if (latest.policyDocumentId().isEmpty()) {
            return false;
        }
        Optional<PolicyDocument> bound = policies.findByTypeAndVersion(type.name(), requiredVersion);
        if (bound.isEmpty()) {
            return false;
        }
        return latest.policyDocumentId().orElseThrow().equals(bound.get().id())
                && latest.consentDecision() == ConsentDecision.ACCEPT;
    }
}
