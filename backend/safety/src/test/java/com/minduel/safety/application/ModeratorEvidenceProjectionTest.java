package com.minduel.safety.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.application.ModeratorEvidenceProjection.AccountEvidence;
import com.minduel.safety.application.ModeratorEvidenceProjection.BattleEvidence;
import com.minduel.safety.application.ModeratorEvidenceProjection.ConnectionEvidence;
import com.minduel.safety.application.ModeratorEvidenceProjection.EvidencePack;
import com.minduel.safety.application.ModeratorEvidenceProjection.EvidenceSources;
import com.minduel.safety.application.ModeratorEvidenceProjection.PriorActionEvidence;
import com.minduel.safety.application.ModeratorEvidenceProjection.ScoreFairnessEvidence;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1383 ModeratorEvidenceProjection")
final class ModeratorEvidenceProjectionTest {
    private static final Instant T0 = Instant.parse("2026-07-28T14:00:00Z");
    private final ModeratorEvidenceProjection projection = new ModeratorEvidenceProjection();

    @Test
    void returnsMinimisedAccountBattleScoreFairnessConnectionAndPriorActions() {
        UUID caseId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        AccountEvidence reporter = new AccountEvidence(
                UUID.randomUUID(), "Alpha", "ACTIVE", T0.minusSeconds(86400), 0, 0);
        AccountEvidence target = new AccountEvidence(
                UUID.randomUUID(), "Bravo", "ACTIVE", T0.minusSeconds(172800), 2, 1);
        BattleEvidence battle = new BattleEvidence(
                UUID.randomUUID(), "COMPLETED", "en", T0.minusSeconds(3600), T0, 10);
        List<ScoreFairnessEvidence> scores = List.of(
                new ScoreFairnessEvidence(1, 8, 7, "FAIR", "UNFAIR"),
                new ScoreFairnessEvidence(2, 6, 9, "FAIR", "FAIR"));
        ConnectionEvidence connection = new ConnectionEvidence(true, true, true, false, 1, 2);
        List<PriorActionEvidence> prior = List.of(new PriorActionEvidence(
                UUID.randomUUID(), "WARNING", "HARASSMENT", T0.minusSeconds(100000), null));

        EvidencePack pack = projection.project(new EvidenceSources(
                caseId,
                reportId,
                "HARASSMENT",
                "MEDIUM",
                reporter,
                target,
                battle,
                scores,
                connection,
                prior));

        assertEquals(caseId, pack.caseId());
        assertEquals(reportId, pack.reportId());
        assertEquals("HARASSMENT", pack.reasonCode());
        assertEquals(2, pack.scoresAndFairness().size());
        assertEquals(1, pack.priorActionsAgainstTarget().size());
        assertEquals("Bravo", pack.target().publicAlias());
        assertEquals(10, pack.battle().completedRounds());
        assertTrue(pack.publicFields().containsKey("battleId"));
        assertTrue(pack.publicFields().containsKey("priorSanctionCount"));
        assertFalse(projection.includesRawAudioOrVectors());
    }

    @Test
    void excludesRawAudioAndUnnecessaryVectorsFromPublicFields() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ModeratorEvidenceProjection.assertNoForbiddenFields(
                        Map.of("affinityVector", List.of(0.1, 0.2))));
        assertThrows(
                IllegalArgumentException.class,
                () -> ModeratorEvidenceProjection.assertNoForbiddenFields(
                        Map.of("rawAudio", "base64...")));
        assertThrows(
                IllegalArgumentException.class,
                () -> ModeratorEvidenceProjection.assertNoForbiddenFields(
                        Map.of("transcript", "hello")));
        for (String forbidden : ModeratorEvidenceProjection.FORBIDDEN_FIELDS) {
            assertTrue(forbidden.toLowerCase().matches(".*(audio|vector|transcript|recording|email|phone|identity|fingerprint|strike).*")
                    || forbidden.equals("pcm")
                    || forbidden.equals("recordingUrl"));
        }
    }
}
