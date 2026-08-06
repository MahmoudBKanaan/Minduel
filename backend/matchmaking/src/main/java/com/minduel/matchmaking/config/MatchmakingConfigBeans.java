package com.minduel.matchmaking.config;

import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.matchmaking.application.QueueWorkAdmission;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires typed matchmaking runtime configuration (KB §16.2 rate limits, §11.4 pair-score thresholds).
 */
@Configuration
public class MatchmakingConfigBeans {

    @Bean
    TypedRuntimeConfiguration matchmakingTypedRuntimeConfiguration() {
        TypedRuntimeConfiguration runtime = new TypedRuntimeConfiguration();
        QueueRateLimitConfigurationSupport.register(runtime);
        CompatibilityThresholdConfigurationSupport.register(runtime);
        return runtime;
    }

    @Bean
    QueueRateLimitConfiguration queueRateLimitConfiguration(TypedRuntimeConfiguration runtime) {
        return QueueRateLimitConfigurationSupport.load(runtime);
    }

    @Bean
    CompatibilityThresholdConfiguration compatibilityThresholdConfiguration(TypedRuntimeConfiguration runtime) {
        return CompatibilityThresholdConfigurationSupport.load(runtime);
    }

    @Bean
    QueueWorkAdmission queueWorkAdmission() {
        return new QueueWorkAdmission();
    }
}
