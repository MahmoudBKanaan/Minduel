package com.minduel.config;

import com.minduel.battle.application.media.MediaAdmissionPolicy;
import com.minduel.common.feature.FeatureGateService;
import com.minduel.common.feature.KillSwitch;
import com.minduel.matchmaking.application.port.MatchmakingKillSwitchPort;
import com.minduel.progression.application.ProgressionKillSwitchPolicy;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/** Typed, fail-closed operational feature and kill-switch adapters. */
@Configuration(proxyBeanMethods = false)
class FeatureFlagRuntimeConfig {
    @Bean
    FeatureGateService featureGateService(
            NamedParameterJdbcTemplate jdbc, RuntimeProperties.FeatureFlags configuredFlags) {
        FeatureGateService gates = new FeatureGateService();
        gates.setFeatureFlag("random_matching", configuredFlags.randomMatchingEnabled());
        gates.setFeatureFlag("competition_queues", configuredFlags.competitionQueueEnabled());
        gates.setFeatureFlag("media_grants", configuredFlags.liveAudioEnabled());
        gates.setFeatureFlag("progression", configuredFlags.progressionEnabled());

        Map<String, Boolean> switches = new LinkedHashMap<>();
        switches.put(KillSwitch.RANDOM_MATCHING.configurationKey(), !configuredFlags.randomMatchingEnabled());
        switches.put(KillSwitch.COMPETITION_QUEUES.configurationKey(), !configuredFlags.competitionQueueEnabled());
        switches.put(KillSwitch.MEDIA_GRANTS.configurationKey(), !configuredFlags.liveAudioEnabled());
        switches.put(KillSwitch.PROGRESSION.configurationKey(), !configuredFlags.progressionEnabled());
        try {
            jdbc.queryForList("""
                    SELECT key, enabled FROM minduel.feature_flag
                     WHERE environment='LOCAL' AND key LIKE 'kill-switch.%'
                    """, Map.of()).forEach(row -> {
                String key = row.get("key").toString().substring("kill-switch.".length());
                switches.put(key.toUpperCase(Locale.ROOT).replace('-', '_'), Boolean.TRUE.equals(row.get("enabled")));
            });
        } catch (DataAccessException ignored) {
            // Flyway/readiness remains authoritative; safe configured defaults are retained until available.
        }
        gates.replaceKillSwitches(switches);
        return gates;
    }

    @Bean
    MediaAdmissionPolicy mediaAdmissionPolicy(
            RuntimeProperties.FeatureFlags flags, RuntimeProperties.OperationalLimits limits) {
        return new MediaAdmissionPolicy(
                flags.liveAudioEnabled(),
                limits.maximumActiveRooms(),
                MediaAdmissionPolicy.MINDUEL_PARTICIPANTS_PER_ROOM,
                limits.maximumMediaSessionDuration());
    }

    @Bean
    MatchmakingKillSwitchPort matchmakingKillSwitches(RuntimeProperties.FeatureFlags flags) {
        return new MatchmakingKillSwitchPort() {
            @Override
            public boolean isRandomMatchDisabled() {
                return !flags.randomMatchingEnabled();
            }

            @Override
            public boolean isCompetitionQueueDisabled() {
                return !flags.competitionQueueEnabled();
            }
        };
    }

    @Bean
    @org.springframework.context.annotation.Primary
    ProgressionKillSwitchPolicy progressionKillSwitch(RuntimeProperties.FeatureFlags flags) {
        return ProgressionKillSwitchPolicy.enabled(flags.progressionEnabled());
    }
}
