package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;

class LocalObjectStorageTest {
    private static final Instant NOW = Instant.parse("2026-08-09T00:00:00Z");

    @TempDir
    Path root;

    @Test
    void storesOnlyApprovedMediaUnderCanonicalRoot() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        LocalObjectStorage storage = new LocalObjectStorage(jdbc, Clock.fixed(NOW, ZoneOffset.UTC), root.toString());
        byte[] content = {1, 2, 3};

        LocalObjectStorage.StoredAsset stored = storage.approve(
                UUID.randomUUID(),
                "avatars/curated.webp",
                "image/webp",
                new ByteArrayInputStream(content),
                NOW.plusSeconds(60));

        assertArrayEquals(content, Files.readAllBytes(stored.path()));
        assertThrows(
                IllegalArgumentException.class,
                () -> storage.approve(
                        UUID.randomUUID(), "../escape.webp", "image/webp", new ByteArrayInputStream(content), null));
        assertThrows(
                IllegalArgumentException.class,
                () -> storage.approve(
                        UUID.randomUUID(),
                        "avatars/script.svg",
                        "image/svg+xml",
                        new ByteArrayInputStream(content),
                        null));
    }
}
