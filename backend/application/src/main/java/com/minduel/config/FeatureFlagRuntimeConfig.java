package com.minduel.config;

import com.minduel.matchmaking.application.port.MatchmakingKillSwitchPort;
import com.minduel.progression.application.ProgressionKillSwitchPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Typed, fail-closed operational feature and kill-switch adapters. */
@Configuration(proxyBeanMethods = false)
class FeatureFlagRuntimeConfig {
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
