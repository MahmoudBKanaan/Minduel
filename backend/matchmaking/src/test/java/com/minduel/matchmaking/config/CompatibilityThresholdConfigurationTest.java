package com.minduel.matchmaking.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.common.json.StrictObjectMapperConfig;
import com.minduel.matchmaking.application.WaitingFairnessBonus;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

final class CompatibilityThresholdConfigurationTest {
    private final ObjectMapper mapper = StrictObjectMapperConfig.commandObjectMapper();

    @Test
    void initialDefaultsMatchKnowledgeBase() {
        CompatibilityThresholdConfiguration config =
                CompatibilityThresholdConfiguration.initialDefaults();
        assertEquals(0, config.initialMinPairScore().compareTo(new BigDecimal("0.62")));
        assertEquals(0, config.intermediateMinPairScore().compareTo(new BigDecimal("0.55")));
        assertEquals(0, config.minimumAfterWaitRelaxation().compareTo(new BigDecimal("0.48")));
        assertEquals(0, config.minimumPairScoreForWaitSeconds(0).compareTo(new BigDecimal("0.62")));
        assertEquals(0, config.minimumPairScoreForWaitSeconds(89).compareTo(new BigDecimal("0.62")));
        assertEquals(0, config.minimumPairScoreForWaitSeconds(90).compareTo(new BigDecimal("0.55")));
        assertEquals(
                0, config.minimumPairScoreForWaitSeconds(180).compareTo(new BigDecimal("0.48")));
    }

    @Test
    void alignsWithWaitingFairnessSoftThresholds() {
        CompatibilityThresholdConfiguration config =
                CompatibilityThresholdConfiguration.initialDefaults();
        assertEquals(
                0,
                config.initialMinPairScore().compareTo(WaitingFairnessBonus.MIN_PAIR_SCORE_BAND1));
        assertEquals(
                0,
                config.minimumAfterWaitRelaxation()
                        .compareTo(WaitingFairnessBonus.MIN_PAIR_SCORE_BAND3));
    }

    @Test
    void registersInTypedRuntimeConfiguration() {
        TypedRuntimeConfiguration runtime = new TypedRuntimeConfiguration(mapper);
        CompatibilityThresholdConfigurationSupport.register(runtime, mapper);
        CompatibilityThresholdConfiguration loaded =
                CompatibilityThresholdConfigurationSupport.load(runtime);
        assertEquals(CompatibilityThresholdConfiguration.initialDefaults(), loaded);
        assertTrue(runtime.registeredMinimumVersions()
                .containsKey(CompatibilityThresholdConfiguration.CONFIG_KEY));
    }

    @Test
    void initialJsonResourceMatchesDefaults() throws Exception {
        try (InputStream in =
                getClass().getResourceAsStream("/config/pair-score-thresholds.initial.json")) {
            assertTrue(in != null);
            CompatibilityThresholdConfiguration fromResource = mapper.readValue(
                    new String(in.readAllBytes(), StandardCharsets.UTF_8),
                    CompatibilityThresholdConfiguration.class);
            assertEquals(CompatibilityThresholdConfiguration.initialDefaults(), fromResource);
        }
    }

    @Test
    void thresholdsMustNeverAppearInPublicEligibilityMessages() {
        for (DenialReason reason : DenialReason.values()) {
            String message = QueueEligibility.denied(reason).publicMessage();
            CompatibilityThresholdConfigurationSupport.assertNotPubliclyDisclosed(message);
            QueueEligibility.assertSafePublicText(message);
        }
        assertThrows(
                IllegalArgumentException.class,
                () -> CompatibilityThresholdConfigurationSupport.assertNotPubliclyDisclosed(
                        "minimum pair score 0.62 required"));
        assertThrows(
                IllegalArgumentException.class,
                () -> CompatibilityThresholdConfigurationSupport.assertNotPubliclyDisclosed(
                        "relaxed to 0.48"));
    }

    @Test
    void rejectsIncreasingThresholdsWithRelaxation() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompatibilityThresholdConfiguration(
                        new BigDecimal("0.40"),
                        new BigDecimal("0.50"),
                        new BigDecimal("0.60")));
    }
}
