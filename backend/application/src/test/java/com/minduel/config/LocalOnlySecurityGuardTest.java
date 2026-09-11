package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

final class LocalOnlySecurityGuardTest {
    @Test
    void permitsReviewedRelaxationsOnlyUnderTheSingleLocalProfile() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("minduel.authentication.local-provider-enabled", "true")
                .withProperty("minduel.admin.local-provider-enabled", "true")
                .withProperty("minduel.security.tls-required", "false");
        environment.setActiveProfiles("local");
        assertThatCode(() -> new LocalOnlySecurityGuard(environment).validate()).doesNotThrowAnyException();
    }

    @Test
    void rejectsACombinedLocalAndProductionProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("local", "production");
        assertThatThrownBy(() -> new LocalOnlySecurityGuard(environment).validate())
                .hasMessageContaining("cannot be combined");
    }

    @Test
    void rejectsEveryLocalSecurityMarkerOutsideLocal() {
        for (String property :
                new String[] {"minduel.authentication.local-provider-enabled", "minduel.admin.local-provider-enabled"
                }) {
            MockEnvironment environment = production().withProperty(property, "true");
            assertThatThrownBy(() -> new LocalOnlySecurityGuard(environment).validate())
                    .hasMessageContaining("only in the local profile");
        }
        assertThatThrownBy(() -> new LocalOnlySecurityGuard(production()
                                .withProperty("minduel.livekit.signaling-url", "ws://livekit.example.invalid"))
                        .validate())
                .hasMessageContaining("must use wss://");
        assertThatThrownBy(() -> new LocalOnlySecurityGuard(production()
                                .withProperty("minduel.authentication.local-provider-key", "synthetic-local-key"))
                        .validate())
                .hasMessageContaining("local-only value");
        assertThatThrownBy(
                        () -> new LocalOnlySecurityGuard(production().withProperty("minduel.mail.start-tls", "false"))
                                .validate())
                .hasMessageContaining("cannot be false");
        assertThatThrownBy(() -> new LocalOnlySecurityGuard(
                                production().withProperty("minduel.turn.urls", "turn:turn.example.invalid:3478"))
                        .validate())
                .hasMessageContaining("must use turns:");
    }

    private static MockEnvironment production() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("production");
        return environment;
    }
}
