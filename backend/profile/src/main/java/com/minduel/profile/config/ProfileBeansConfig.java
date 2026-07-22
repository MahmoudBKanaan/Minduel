package com.minduel.profile.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ProfileBeansConfig {
    @Bean
    public AliasRateLimitProperties aliasRateLimitProperties() {
        return AliasRateLimitProperties.productionDefaults();
    }
}
