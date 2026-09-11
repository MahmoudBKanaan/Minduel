package com.minduel.config;

import com.minduel.common.context.CorrelationIdFilter;
import java.time.Clock;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/** Correlation must precede security, controllers, problem mapping and access logs. */
@Configuration(proxyBeanMethods = false)
public class CorrelationConfig {
    @Bean
    FilterRegistrationBean<CorrelationIdFilter> correlationIdFilter(Clock serverClock) {
        FilterRegistrationBean<CorrelationIdFilter> registration =
                new FilterRegistrationBean<>(new CorrelationIdFilter(serverClock));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }
}
