package com.minduel.battle.media;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.battle.application.media.MediaQualityEventService;
import com.minduel.battle.application.media.MediaQualityEventService.MediaQualitySample;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1371: media privacy scan — configs, logs models and storage surfaces must not enable
 * recording/egress or store audio payloads (KB no default call recording / D-035).
 */
@DisplayName("1371 MediaPrivacy")
final class MediaPrivacyTest {
    private static final Pattern FORBIDDEN_CONFIG = Pattern.compile(
            "(?i)(\\begress\\s*:|\\brecording\\s*:|cloud[-_ ]?recording|room[-_ ]?composite|"
                    + "\\benable[_-]?recording\\b|\\brecorder\\s*:\\s*true)");

    private static final List<String> FORBIDDEN_AUDIO_FIELD_FRAGMENTS = List.of(
            "audiopayload",
            "pcm",
            "waveform",
            "transcript",
            "rtppayload",
            "rawaudio",
            "opusframe",
            "mediabyte");

    @Test
    void liveKitAndCoturnConfigsHaveNoRecordingOrEgress() throws Exception {
        for (String relative : List.of(
                "infrastructure/livekit/livekit.local.yaml",
                "infrastructure/compose/config/livekit.yaml",
                "infrastructure/coturn/turnserver.local.conf",
                "infrastructure/compose/compose.yaml")) {
            String content = readProjectFile(relative);
            assertFalse(
                    FORBIDDEN_CONFIG.matcher(content).find(),
                    () -> "forbidden recording/egress config in " + relative);
            // Positive: audio-only / no egress comments or absence
            if (relative.contains("livekit")) {
                assertTrue(
                        content.contains("audio/opus") || content.contains("max_participants"),
                        relative + " should describe audio-only two-party rooms");
                assertFalse(content.toLowerCase(Locale.ROOT).contains("mime: video/"));
            }
        }
    }

    @Test
    void qualitySampleModelHasNoAudioPayloadFields() {
        for (RecordComponent component : MediaQualitySample.class.getRecordComponents()) {
            String name = component.getName().toLowerCase(Locale.ROOT);
            for (String forbidden : FORBIDDEN_AUDIO_FIELD_FRAGMENTS) {
                assertFalse(
                        name.contains(forbidden),
                        "MediaQualitySample must not expose audio content field: " + component.getName());
            }
            assertFalse(name.equals("audio"));
            assertFalse(name.equals("payload"));
        }
        List<String> metrics = new MediaQualityEventService().recordedMetricNames();
        assertTrue(metrics.contains("rttMilliseconds"));
        assertFalse(metrics.stream().anyMatch(m -> m.toLowerCase(Locale.ROOT).contains("audio")));
    }

    @Test
    void mediaSourceTreeDoesNotDeclareRecordingStorageTypes() throws Exception {
        List<Path> roots = findMediaJavaRoots();
        assertFalse(roots.isEmpty(), "expected media source roots");
        for (Path root : roots) {
            try (Stream<Path> walk = Files.walk(root)) {
                walk.filter(p -> p.toString().endsWith(".java")).forEach(file -> {
                    try {
                        String src = Files.readString(file, StandardCharsets.UTF_8);
                        String lower = src.toLowerCase(Locale.ROOT);
                        // Allow words in comments that forbid recording; fail on storage of payloads
                        assertFalse(
                                lower.contains("byte[] audiopayload")
                                        || lower.contains("list<byte[]> rtp")
                                        || lower.contains("storeaudio")
                                        || lower.contains("persistrecording"),
                                () -> "audio payload storage pattern in " + file);
                    } catch (Exception ex) {
                        throw new IllegalStateException(file.toString(), ex);
                    }
                });
            }
        }
    }

    @Test
    void prohibitedComponentsDocBansEgress() throws Exception {
        String yaml = readProjectFile("docs/security/prohibited-components.yaml");
        assertTrue(yaml.toLowerCase(Locale.ROOT).contains("egress"));
    }

    private static List<Path> findMediaJavaRoots() {
        List<Path> roots = new ArrayList<>();
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 10 && current != null; i++) {
            Path main = current.resolve(
                    "backend/battle/src/main/java/com/minduel/battle/application/media");
            Path infra = current.resolve(
                    "backend/battle/src/main/java/com/minduel/battle/infrastructure/livekit");
            Path altMain = current.resolve(
                    "minduel/backend/battle/src/main/java/com/minduel/battle/application/media");
            Path altInfra = current.resolve(
                    "minduel/backend/battle/src/main/java/com/minduel/battle/infrastructure/livekit");
            if (Files.isDirectory(main)) {
                roots.add(main);
            }
            if (Files.isDirectory(infra)) {
                roots.add(infra);
            }
            if (Files.isDirectory(altMain)) {
                roots.add(altMain);
            }
            if (Files.isDirectory(altInfra)) {
                roots.add(altInfra);
            }
            if (!roots.isEmpty()) {
                return roots;
            }
            // also try from battle module cwd
            Path localMain = current.resolve("src/main/java/com/minduel/battle/application/media");
            Path localInfra = current.resolve("src/main/java/com/minduel/battle/infrastructure/livekit");
            if (Files.isDirectory(localMain)) {
                roots.add(localMain);
            }
            if (Files.isDirectory(localInfra)) {
                roots.add(localInfra);
            }
            if (!roots.isEmpty()) {
                return roots;
            }
            current = current.getParent();
        }
        return roots;
    }

    private static String readProjectFile(String relative) throws Exception {
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 10 && current != null; i++) {
            Path candidate = current.resolve(relative);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
            Path minduel = current.resolve("minduel").resolve(relative);
            if (Files.isRegularFile(minduel)) {
                return Files.readString(minduel, StandardCharsets.UTF_8);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("file not found: " + relative);
    }
}
