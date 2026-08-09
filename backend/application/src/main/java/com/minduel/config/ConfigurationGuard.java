package com.minduel.config;

import java.util.HashSet;
import java.util.Set;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.stereotype.Component;

/** Rejects unknown top-level {@code minduel.*} namespaces after strict group binding. */
@Component
public final class ConfigurationGuard implements ApplicationRunner {
    private static final Set<String> ALLOWED_NAMESPACES = Set.of(
            "database",
            "redis",
            "authentication",
            "websocket",
            "livekit",
            "turn",
            "mail",
            "features",
            "origins",
            "admin",
            "limits",
            "server",
            "auth",
            "queue",
            "battle",
            "media",
            "security",
            "retention",
            "notification",
            "feature",
            "cors",
            "protocol",
            "status",
            "jobs",
            "assessment",
            "matchmaking",
            "outbox",
            "privacy",
            "restore",
            "storage");
    private final Set<String> configuredPropertyNames;

    public ConfigurationGuard(ConfigurableEnvironment environment) {
        Set<String> names = new HashSet<>();
        for (var source : environment.getPropertySources()) {
            if (source instanceof EnumerablePropertySource<?> enumerable) {
                java.util.Collections.addAll(names, enumerable.getPropertyNames());
            }
        }
        this.configuredPropertyNames = Set.copyOf(names);
    }

    @Override
    public void run(ApplicationArguments args) {
        for (String name : configuredPropertyNames) {
            if (name.startsWith("minduel.")) {
                String remainder = name.substring("minduel.".length());
                String namespace = remainder.contains(".") ? remainder.substring(0, remainder.indexOf('.')) : remainder;
                if (!ALLOWED_NAMESPACES.contains(namespace)) {
                    throw new IllegalStateException("Unknown Minduel configuration property: " + name);
                }
            }
        }
    }
}
