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
                    "minduel.authentication.refresh-hmac-key=cmVmcmVzaC1rZXktbG9jYWwtMzItYnl0ZXMtMDAwMDAw",
                    "minduel.authentication.identity-hmac-key=aWRlbnRpdHktaG1hYy1sb2NhbC0zMmJ5dGVzLTAwMDA=",
                    "minduel.authentication.identity-encryption-key=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
                    "minduel.authentication.local-provider-key=cHJvdmlkZXIta2V5LWxvY2FsLTMyLWJ5dGVzLTAwMDAw",
                    "minduel.authentication.local-provider-enabled=true",
                    "minduel.authentication.issuer=minduel-local",
                    "minduel.authentication.audience=minduel-android",
                    "minduel.authentication.access-token-ttl=PT5M",
                    "minduel.authentication.refresh-token-ttl=P30D",
                    "minduel.authentication.magic-link-ttl=PT15M",
                    "minduel.authentication.magic-link-base-url=https://api.minduel.local/v1/auth/magic-link/redeem");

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

    @Test
    void featureAndKillSwitchDefaultsAreTypedAndFailClosed() {
        new ApplicationContextRunner()
                .withUserConfiguration(FeaturePropertyConfig.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    RuntimeProperties.FeatureFlags flags = context.getBean(RuntimeProperties.FeatureFlags.class);
                    assertThat(flags.publicRegistrationEnabled()).isFalse();
                    assertThat(flags.randomMatchingEnabled()).isFalse();
                    assertThat(flags.competitionQueueEnabled()).isFalse();
                    assertThat(flags.liveAudioEnabled()).isFalse();
                    assertThat(flags.progressionEnabled()).isFalse();
                    assertThat(flags.adminMutationsEnabled()).isFalse();
                    assertThat(flags.outboxDispatchEnabled()).isFalse();
                });
    }

    @Test
    void featureFlagsRejectUncataloguedStringKeys() {
        new ApplicationContextRunner()
                .withUserConfiguration(FeaturePropertyConfig.class)
                .withPropertyValues("minduel.features.controls.unknown=true")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void acceptsStandardOpaqueTurnAndTurnsIceUris() {
        new ApplicationContextRunner()
                .withUserConfiguration(TurnPropertyConfig.class)
                .withPropertyValues(
                        "minduel.turn.urls[0]=turn:turn.minduel.local:3478?transport=udp",
                        "minduel.turn.urls[1]=turns:turn.minduel.local:5349?transport=tcp",
                        "minduel.turn.username=local-user",
                        "minduel.turn.password=local-password-at-least-16")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RuntimeProperties.Authentication.class)
    static class AuthenticationPropertyConfig {}

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RuntimeProperties.FeatureFlags.class)
    static class FeaturePropertyConfig {}

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RuntimeProperties.Turn.class)
    static class TurnPropertyConfig {}
}
