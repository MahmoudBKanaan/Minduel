package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.env.MockEnvironment;

class RuntimePropertiesTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(AuthenticationPropertyConfig.class)
            .withPropertyValues(
                    "minduel.authentication.signing-key=01234567890123456789012345678901",
                    "minduel.authentication.issuer=minduel-local",
                    "minduel.authentication.audience=minduel-android",
                    "minduel.authentication.access-token-ttl=PT5M",
                    "minduel.authentication.refresh-token-ttl=P30D");

    @Test
    void bindsACompleteSafeGroup() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(RuntimeProperties.Authentication.class).issuer())
                    .isEqualTo("minduel-local");
        });
    }

    @Test
    void rejectsUnknownConfiguration() {
        runner.withPropertyValues("minduel.authentication.typohere=true")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void rejectsUnsafeTokenLifetime() {
        runner.withPropertyValues("minduel.authentication.access-token-ttl=PT11M")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void rejectsMissingRequiredConfiguration() {
        runner.withPropertyValues("minduel.authentication.signing-key=")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void rejectsUnknownMinduelNamespace() {
        ConfigurationGuard guard =
                new ConfigurationGuard(new MockEnvironment().withProperty("minduel.typohere.enabled", "true"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> guard.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("minduel.typohere.enabled");
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RuntimeProperties.Authentication.class)
    static class AuthenticationPropertyConfig {}
}
