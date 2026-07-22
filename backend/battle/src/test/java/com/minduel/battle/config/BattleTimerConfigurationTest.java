package com.minduel.battle.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.minduel.battle.application.BattleDeadlineCalculator;
import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.common.json.StrictObjectMapperConfig;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Instant;
import org.junit.jupiter.api.Test;

final class BattleTimerConfigurationTest {
    @Test
    void kbTimerConstantsMatchSpec() {
        assertEquals(20, BattleTimerConfiguration.MATCH_ACCEPTANCE_SECONDS);
        assertEquals(15, BattleTimerConfiguration.AUDIO_CONNECTION_SECONDS);
        assertEquals(90, BattleTimerConfiguration.ANSWER_TURN_SECONDS);
        assertEquals(20, BattleTimerConfiguration.FAIRNESS_RESPONSE_SECONDS);
        assertEquals(60, BattleTimerConfiguration.DISCUSSION_SOFT_SECONDS);
        assertEquals(60, BattleTimerConfiguration.NEXT_ROUND_READINESS_SECONDS);
        assertEquals(60, BattleTimerConfiguration.DISCONNECT_GRACE_SECONDS);

        BattleTimerConfiguration defaults = BattleTimerConfiguration.initialDefaults();
        assertEquals(60, defaults.disconnectGraceSeconds());
    }

    @Test
    void versionedSchemaV4RegistersDisconnectGrace() {
        TypedRuntimeConfiguration runtime = new TypedRuntimeConfiguration();
        BattleTimerConfigurationSupport.register(runtime);
        BattleTimerConfiguration loaded = BattleTimerConfigurationSupport.load(runtime);
        assertEquals(60, loaded.disconnectGraceSeconds());

        JsonNode schema = BattleTimerConfigurationSupport.schema(StrictObjectMapperConfig.commandObjectMapper());
        assertTrue(schema.get("required").toString().contains("DISCONNECT_GRACE_SECONDS"));
        assertTrue(schema.get("properties").has("DISCONNECT_GRACE_SECONDS"));
        assertEquals(4, BattleTimerConfiguration.SCHEMA_VERSION);
    }

    @Test
    void disconnectGraceDeadlineUsesServerTimeProvider() {
        Instant t0 = Instant.parse("2026-07-21T23:00:00Z");
        FixedTimeProvider clock = FixedTimeProvider.at(t0);
        BattleDeadlineCalculator calc = BattleDeadlineCalculator.kbDefaults(clock);
        assertEquals(t0.plusSeconds(60), calc.disconnectGraceDeadlineFromNow());
        clock.advanceMillis(5_000);
        assertEquals(t0.plusSeconds(60), calc.disconnectGraceDeadline(t0));
        assertTrue(calc.isBeforeDeadline(t0.plusSeconds(60)));
    }
}
