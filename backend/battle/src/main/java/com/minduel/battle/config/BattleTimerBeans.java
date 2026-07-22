package com.minduel.battle.config;

import com.minduel.battle.application.BattleDeadlineCalculator;
import com.minduel.common.config.TypedRuntimeConfiguration;
import com.minduel.common.time.SystemTimeProvider;
import com.minduel.common.time.TimeProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires versioned battle timer configuration and server {@link TimeProvider}. */
@Configuration
public class BattleTimerBeans {

    @Bean
    @ConditionalOnMissingBean(TimeProvider.class)
    TimeProvider timeProvider() {
        return new SystemTimeProvider();
    }

    @Bean
    @ConditionalOnMissingBean(TypedRuntimeConfiguration.class)
    TypedRuntimeConfiguration typedRuntimeConfiguration() {
        TypedRuntimeConfiguration runtime = new TypedRuntimeConfiguration();
        BattleTimerConfigurationSupport.register(runtime);
        return runtime;
    }

    @Bean
    BattleTimerConfiguration battleTimerConfiguration(TypedRuntimeConfiguration runtime) {
        if (runtime.minimumVersion(BattleTimerConfiguration.CONFIG_KEY).isEmpty()) {
            BattleTimerConfigurationSupport.register(runtime);
        }
        return BattleTimerConfigurationSupport.load(runtime);
    }

    @Bean
    BattleDeadlineCalculator battleDeadlineCalculator(
            BattleTimerConfiguration timers, TimeProvider timeProvider) {
        return new BattleDeadlineCalculator(timers, timeProvider);
    }
}
