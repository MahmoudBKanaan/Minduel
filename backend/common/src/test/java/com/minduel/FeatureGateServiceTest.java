package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.feature.FeatureGateService;
import com.minduel.common.feature.FeatureGateService.GateDecision;
import com.minduel.common.time.FixedTimeProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FeatureGateServiceTest {

    @Test
    void killSwitchPrecedenceOverEnabledFeatureFlags() {
        FeatureGateService gates = new FeatureGateService(7L);
        gates.setFeatureFlag("live.battle", true);
        gates.setFeatureFlag("matchmaking.random", true);
        gates.replaceKillSwitches(Map.of("ks-new-battles", true));

        GateDecision battle = gates.evaluate("live.battle");
        assertFalse(battle.allowed());
        assertTrue(battle.killSwitchOverride());
        assertEquals(FeatureGateService.REASON_NEW_BATTLES_DISABLED, battle.reason());
        assertFalse(battle.staleCacheFallback());
        assertEquals(7L, gates.killSwitchVersion());

        // Feature flag alone would allow; kill switch still wins for matchmaking switch.
        gates.replaceKillSwitches(Map.of("ks-new-battles", false, "ks-matchmaking", true));
        GateDecision match = gates.evaluate("matchmaking.random");
        assertFalse(match.allowed());
        assertEquals(FeatureGateService.REASON_MATCHMAKING_DISABLED, match.reason());
        assertTrue(match.killSwitchOverride());
    }

    @Test
    void maintenanceKillSwitchOverridesEverything() {
        FeatureGateService gates = new FeatureGateService();
        gates.setFeatureFlag("any.feature", true);
        gates.replaceKillSwitches(Map.of("maintenance", true));

        GateDecision decision = gates.evaluate("any.feature");
        assertFalse(decision.allowed());
        assertEquals(FeatureGateService.REASON_MAINTENANCE, decision.reason());
        assertTrue(decision.killSwitchOverride());
    }

    @Test
    void featureFlagDisabledReturnsStableReason() {
        FeatureGateService gates = new FeatureGateService();
        gates.setFeatureFlag("recommendations.canvas", false);

        GateDecision decision = gates.evaluate("recommendations.canvas");
        assertFalse(decision.allowed());
        assertFalse(decision.killSwitchOverride());
        assertEquals(FeatureGateService.REASON_FEATURE_DISABLED, decision.reason());
        assertTrue(decision.degradedModeView().containsKey("degraded"));
    }

    @Test
    void allowedWhenFlagEnabledAndNoKillSwitch() {
        FeatureGateService gates = new FeatureGateService();
        gates.setFeatureFlag("history.export", true);
        gates.replaceKillSwitches(Map.of("ks-new-battles", false));

        GateDecision decision = gates.evaluate("history.export");
        assertTrue(decision.allowed());
        assertTrue(gates.isAllowed("history.export"));
    }

    @Test
    void featureScopedKillSwitchAndUnknownFeature() {
        FeatureGateService gates = new FeatureGateService();
        gates.setFeatureFlag("chat.hints", true);
        gates.replaceKillSwitches(Map.of("kill.chat.hints", true));

        GateDecision killed = gates.evaluate("chat.hints");
        assertFalse(killed.allowed());
        assertEquals(FeatureGateService.REASON_KILL_SWITCH, killed.reason());

        GateDecision unknown = gates.evaluate("not.registered");
        assertFalse(unknown.allowed());
        assertEquals(FeatureGateService.REASON_UNKNOWN_FEATURE, unknown.reason());
    }

    @Test
    void staleCacheFallbackKeepsLastKnownKillSwitches() {
        Instant t0 = Instant.parse("2026-07-19T12:00:00Z");
        FixedTimeProvider clock = FixedTimeProvider.at(t0);
        FeatureGateService gates =
                new FeatureGateService(1L, Duration.ofSeconds(30), clock);

        gates.setFeatureFlag("live.battle", true);
        gates.replaceKillSwitches(Map.of("ks-new-battles", true), t0);
        assertFalse(gates.isKillSwitchCacheStale());

        // Cache expires; last-known kill switch still enforced (fail closed).
        clock.set(t0.plusSeconds(31));
        assertTrue(gates.isKillSwitchCacheStale());
        GateDecision decision = gates.evaluate("live.battle");
        assertFalse(decision.allowed());
        assertEquals(FeatureGateService.REASON_NEW_BATTLES_DISABLED, decision.reason());
        assertTrue(decision.killSwitchOverride());
        assertTrue(decision.staleCacheFallback());
        assertTrue(Boolean.TRUE.equals(decision.degradedModeView().get("staleCacheFallback")));
    }

    @Test
    void staleCacheWithoutSnapshotFailsClosedForLiveCapabilities() {
        Instant t0 = Instant.parse("2026-07-19T13:00:00Z");
        FixedTimeProvider clock = FixedTimeProvider.at(t0);
        FeatureGateService gates =
                new FeatureGateService(1L, Duration.ofSeconds(30), clock);

        gates.setFeatureFlag("live.battle", true);
        // Never loaded durable kill switches → stale + failsafe.
        assertTrue(gates.isKillSwitchCacheStale());
        GateDecision decision = gates.evaluate("live.battle");
        assertFalse(decision.allowed());
        assertEquals(FeatureGateService.REASON_STALE_CACHE_FAILSAFE, decision.reason());
        assertTrue(decision.staleCacheFallback());
        assertTrue(decision.killSwitchOverride());
    }

    @Test
    void markKillSwitchCacheStaleUsesLastKnownSwitches() {
        Instant t0 = Instant.parse("2026-07-19T14:00:00Z");
        FixedTimeProvider clock = FixedTimeProvider.at(t0);
        FeatureGateService gates =
                new FeatureGateService(2L, Duration.ofSeconds(60), clock);

        gates.setFeatureFlag("matchmaking.random", true);
        gates.replaceKillSwitches(Map.of("ks-matchmaking", true), t0);
        gates.markKillSwitchCacheStale();
        assertTrue(gates.isKillSwitchCacheStale());

        GateDecision decision = gates.evaluate("matchmaking.random");
        assertFalse(decision.allowed());
        assertEquals(FeatureGateService.REASON_MATCHMAKING_DISABLED, decision.reason());
        assertTrue(decision.staleCacheFallback());
    }

    @Test
    void staleCacheFailsafeWhenLiveSwitchWasOffButCacheExpired() {
        Instant t0 = Instant.parse("2026-07-19T15:00:00Z");
        FixedTimeProvider clock = FixedTimeProvider.at(t0);
        FeatureGateService gates =
                new FeatureGateService(3L, Duration.ofSeconds(10), clock);

        gates.setFeatureFlag("queue.join", true);
        gates.replaceKillSwitches(Map.of("ks-new-battles", false), t0);
        clock.set(t0.plusSeconds(11));

        GateDecision decision = gates.evaluate("queue.join");
        assertFalse(decision.allowed());
        assertEquals(FeatureGateService.REASON_STALE_CACHE_FAILSAFE, decision.reason());
        assertTrue(decision.staleCacheFallback());
    }
}
