package com.minduel.config;

import com.minduel.common.time.SystemTimeProvider;
import com.minduel.common.time.TimeProvider;
import java.time.Clock;
import java.time.ZoneOffset;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Authoritative server time foundation. */
@Configuration(proxyBeanMethods = false)
public class ApplicationFoundationConfig {
    @Bean
    Clock serverClock() {
        Clock clock = Clock.systemUTC();
        if (!ZoneOffset.UTC.equals(clock.getZone())) {
            throw new IllegalStateException("authoritative server Clock must use UTC");
        }
        return clock;
    }

    @Bean
    TimeProvider timeProvider(Clock serverClock) {
        return new SystemTimeProvider(serverClock);
    }

    @Bean
    com.minduel.safety.config.ReportRateLimitProperties reportRateLimitProperties() {
        return com.minduel.safety.config.ReportRateLimitProperties.productionDefaults();
    }
}
