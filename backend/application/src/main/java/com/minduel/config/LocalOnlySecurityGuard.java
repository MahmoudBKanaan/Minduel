package com.minduel.config;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Prevents local authentication and transport relaxations from crossing a runtime profile boundary. */
@Component
public final class LocalOnlySecurityGuard implements ApplicationRunner {
    private static final Set<String> LOCAL_PROFILES = Set.of("local", "test");
    private static final List<String> BOOLEAN_RELAXATIONS =
            List.of("minduel.authentication.local-provider-enabled", "minduel.admin.local-provider-enabled");
    private static final List<String> SECURE_BOOLEAN_REQUIREMENTS = List.of(
            "minduel.database.tls",
            "minduel.database.tls-required",
            "minduel.redis.tls",
            "minduel.media.tls",
            "minduel.mail.start-tls",
            "minduel.security.tls-required");
    private static final List<String> LOCAL_MARKER_PROPERTIES = List.of(
            "minduel.authentication.local-provider-key",
            "minduel.admin.local-provider-key",
            "minduel.authentication.magic-link-base-url",
            "minduel.livekit.control-url",
            "minduel.livekit.signaling-url",
            "minduel.turn.urls",
            "minduel.admin.origin",
            "minduel.origins.allowed",
            "minduel.security.kms-key-id",
            "minduel.notification.local-email-recipient");

    private final Environment environment;

    public LocalOnlySecurityGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        validate();
    }

    void validate() {
        Set<String> profiles = Set.copyOf(Arrays.asList(environment.getActiveProfiles()));
        if (profiles.contains("local")) {
            if (profiles.size() != 1) {
                throw new IllegalStateException("The local profile cannot be combined with another runtime profile");
            }
            return;
        }
        if (!profiles.isEmpty() && profiles.stream().allMatch(LOCAL_PROFILES::contains)) {
            return;
        }
        for (String property : BOOLEAN_RELAXATIONS) {
            if (environment.getProperty(property, Boolean.class, false)) {
                throw new IllegalStateException(property + " is permitted only in the local profile");
            }
        }
        for (String property : SECURE_BOOLEAN_REQUIREMENTS) {
            if ("false".equalsIgnoreCase(environment.getProperty(property))) {
                throw new IllegalStateException(property + " cannot be false outside the local profile");
            }
        }
        for (String property : LOCAL_MARKER_PROPERTIES) {
            String value = environment.getProperty(property, "").toLowerCase(Locale.ROOT);
            if (value.contains(".minduel.local") || value.contains("synthetic-local") || value.contains("local-only")) {
                throw new IllegalStateException(property + " contains a local-only value outside the local profile");
            }
        }
        requireSecureScheme("minduel.authentication.magic-link-base-url", "https://");
        requireSecureScheme("minduel.livekit.control-url", "https://");
        requireSecureScheme("minduel.livekit.signaling-url", "wss://");
        requireSecureScheme("minduel.admin.origin", "https://");
        rejectPlainTurnUrls();
    }

    private void requireSecureScheme(String property, String scheme) {
        String value = environment.getProperty(property, "");
        if (!value.isBlank() && !value.toLowerCase(Locale.ROOT).startsWith(scheme)) {
            throw new IllegalStateException(property + " must use " + scheme + " outside the local profile");
        }
    }

    private void rejectPlainTurnUrls() {
        String value = environment.getProperty("minduel.turn.urls", "").toLowerCase(Locale.ROOT);
        if (value.contains("turn:") && !value.contains("turns:")) {
            throw new IllegalStateException("minduel.turn.urls must use turns: outside the local profile");
        }
    }
}
