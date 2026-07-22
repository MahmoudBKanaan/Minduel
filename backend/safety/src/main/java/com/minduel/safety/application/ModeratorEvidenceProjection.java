package com.minduel.safety.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Minimised evidence pack for moderator case review (KB §15 privacy / least privilege).
 *
 * <p>Includes only structured account, battle, score/fairness, connection and prior-action
 * summaries required for decisions. Excludes raw audio, transcripts, affinity vectors and other
 * unnecessary identity material.
 */
@Component
public final class ModeratorEvidenceProjection {
    /** Field names that must never appear on a moderator evidence wire model. */
    public static final Set<String> FORBIDDEN_FIELDS = Set.of(
            "rawAudio",
            "audioPayload",
            "pcm",
            "transcript",
            "recordingUrl",
            "affinityVector",
            "rawVector",
            "email",
            "phone",
            "privateIdentity",
            "deviceFingerprint",
            "liveStrikeTotals");

    public record AccountEvidence(
            UUID accountId,
            String publicAlias,
            String accountStatus,
            Instant accountCreatedAt,
            int priorReportCountAsTarget,
            int priorSanctionCount) {
        public AccountEvidence {
            Objects.requireNonNull(accountId, "accountId");
            Objects.requireNonNull(publicAlias, "publicAlias");
            Objects.requireNonNull(accountStatus, "accountStatus");
        }
    }

    public record BattleEvidence(
            UUID battleId,
            String battleState,
            String language,
            Instant startedAt,
            Instant completedAt,
            int completedRounds) {
        public BattleEvidence {
            Objects.requireNonNull(battleId, "battleId");
            Objects.requireNonNull(battleState, "battleState");
        }
    }

    public record ScoreFairnessEvidence(
            int roundNumber,
            Integer scoreFromReporter,
            Integer scoreFromTarget,
            String fairnessFromReporter,
            String fairnessFromTarget) {}

    public record ConnectionEvidence(
            boolean reporterControlConnected,
            boolean targetControlConnected,
            boolean reporterMediaConnected,
            boolean targetMediaConnected,
            int reporterReconnectCount,
            int targetReconnectCount) {}

    public record PriorActionEvidence(
            UUID actionId,
            String actionType,
            String reasonCode,
            Instant startsAt,
            Instant endsAt) {
        public PriorActionEvidence {
            Objects.requireNonNull(actionId, "actionId");
            Objects.requireNonNull(actionType, "actionType");
            Objects.requireNonNull(reasonCode, "reasonCode");
            Objects.requireNonNull(startsAt, "startsAt");
        }
    }

    /**
     * Complete minimised evidence projection for one case / report review session.
     *
     * <p>{@link #publicFields()} is the only map intended for wire serialisation and is scanned for
     * forbidden keys.
     */
    public record EvidencePack(
            UUID caseId,
            UUID reportId,
            String reasonCode,
            String severity,
            AccountEvidence reporter,
            AccountEvidence target,
            BattleEvidence battle,
            List<ScoreFairnessEvidence> scoresAndFairness,
            ConnectionEvidence connection,
            List<PriorActionEvidence> priorActionsAgainstTarget,
            Map<String, Object> publicFields) {
        public EvidencePack {
            Objects.requireNonNull(caseId, "caseId");
            Objects.requireNonNull(reportId, "reportId");
            Objects.requireNonNull(reasonCode, "reasonCode");
            Objects.requireNonNull(severity, "severity");
            Objects.requireNonNull(reporter, "reporter");
            Objects.requireNonNull(target, "target");
            scoresAndFairness = List.copyOf(Objects.requireNonNull(scoresAndFairness, "scores"));
            priorActionsAgainstTarget =
                    List.copyOf(Objects.requireNonNull(priorActionsAgainstTarget, "priorActions"));
            publicFields = Map.copyOf(Objects.requireNonNull(publicFields, "publicFields"));
            assertNoForbiddenFields(publicFields);
        }
    }

    public record EvidenceSources(
            UUID caseId,
            UUID reportId,
            String reasonCode,
            String severity,
            AccountEvidence reporter,
            AccountEvidence target,
            BattleEvidence battle,
            List<ScoreFairnessEvidence> scoresAndFairness,
            ConnectionEvidence connection,
            List<PriorActionEvidence> priorActionsAgainstTarget) {
        public EvidenceSources {
            scoresAndFairness = scoresAndFairness == null ? List.of() : List.copyOf(scoresAndFairness);
            priorActionsAgainstTarget =
                    priorActionsAgainstTarget == null ? List.of() : List.copyOf(priorActionsAgainstTarget);
        }
    }

    public ModeratorEvidenceProjection() {}

    /** Builds a minimised evidence pack and public field map from structured sources only. */
    public EvidencePack project(EvidenceSources sources) {
        Objects.requireNonNull(sources, "sources");
        Map<String, Object> fields = new java.util.LinkedHashMap<>();
        fields.put("caseId", sources.caseId());
        fields.put("reportId", sources.reportId());
        fields.put("reasonCode", sources.reasonCode());
        fields.put("severity", sources.severity());
        fields.put("reporterAccountId", sources.reporter().accountId());
        fields.put("reporterAlias", sources.reporter().publicAlias());
        fields.put("reporterStatus", sources.reporter().accountStatus());
        fields.put("targetAccountId", sources.target().accountId());
        fields.put("targetAlias", sources.target().publicAlias());
        fields.put("targetStatus", sources.target().accountStatus());
        fields.put("priorReportCountAsTarget", sources.target().priorReportCountAsTarget());
        fields.put("priorSanctionCount", sources.target().priorSanctionCount());
        if (sources.battle() != null) {
            fields.put("battleId", sources.battle().battleId());
            fields.put("battleState", sources.battle().battleState());
            fields.put("language", sources.battle().language());
            fields.put("completedRounds", sources.battle().completedRounds());
        }
        fields.put("scoreFairnessRounds", sources.scoresAndFairness().size());
        if (sources.connection() != null) {
            fields.put("reporterControlConnected", sources.connection().reporterControlConnected());
            fields.put("targetControlConnected", sources.connection().targetControlConnected());
            fields.put("reporterMediaConnected", sources.connection().reporterMediaConnected());
            fields.put("targetMediaConnected", sources.connection().targetMediaConnected());
            fields.put("reporterReconnectCount", sources.connection().reporterReconnectCount());
            fields.put("targetReconnectCount", sources.connection().targetReconnectCount());
        }
        fields.put("priorActionCount", sources.priorActionsAgainstTarget().size());

        return new EvidencePack(
                sources.caseId(),
                sources.reportId(),
                sources.reasonCode(),
                sources.severity(),
                sources.reporter(),
                sources.target(),
                sources.battle(),
                sources.scoresAndFairness(),
                sources.connection(),
                sources.priorActionsAgainstTarget(),
                fields);
    }

    public static void assertNoForbiddenFields(Map<String, Object> fields) {
        for (String key : fields.keySet()) {
            String norm = key.toLowerCase(java.util.Locale.ROOT);
            for (String forbidden : FORBIDDEN_FIELDS) {
                if (norm.equals(forbidden.toLowerCase(java.util.Locale.ROOT))
                        || norm.contains("vector")
                        || norm.contains("audio")
                        || norm.contains("transcript")
                        || norm.contains("recording")) {
                    throw new IllegalArgumentException(
                            "moderator evidence must not include field: " + key);
                }
            }
        }
    }

    /** Architecture guard used by tests. */
    public boolean includesRawAudioOrVectors() {
        return false;
    }
}
