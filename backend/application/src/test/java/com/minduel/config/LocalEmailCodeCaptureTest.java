package com.minduel.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class LocalEmailCodeCaptureTest {
    private final Instant now = Instant.parse("2026-09-10T12:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withBean(Clock.class, () -> clock)
            .withUserConfiguration(LocalEmailCodeCapture.class);

    @Test
    void previewRequiresBothLocalProfileAndExplicitLocalAuthentication() {
        context.run(c -> assertThat(c).doesNotHaveBean(LocalEmailCodeCapture.class));
        context.withPropertyValues("spring.profiles.active=production", "minduel.authentication.local-provider-enabled=true")
                .run(c -> assertThat(c).doesNotHaveBean(LocalEmailCodeCapture.class));
        context.withPropertyValues("spring.profiles.active=local", "minduel.authentication.local-provider-enabled=false")
                .run(c -> assertThat(c).doesNotHaveBean(LocalEmailCodeCapture.class));
        context.withPropertyValues("spring.profiles.active=local", "minduel.authentication.local-provider-enabled=true")
                .run(c -> assertThat(c).hasSingleBean(LocalEmailCodeCapture.class));
    }

    @Test
    void onlyMatchingUnexpiredChallengeCanBePreviewed() {
        var capture = new LocalEmailCodeCapture(clock);
        var id = UUID.randomUUID();
        capture.record(id, "012345", now.plusSeconds(60));
        assertThat(capture.find(id)).isEqualTo("012345");
        assertThat(capture.find(UUID.randomUUID())).isNull();
        capture.record(id, "654321", now);
        assertThat(capture.find(id)).isNull();
    }
}
