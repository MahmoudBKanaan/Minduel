package com.minduel.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Filesystem-backed local object store with canonical-root, allow-list and expiry enforcement. */
@Service
public class LocalObjectStorage {
    private static final long MAX_ASSET_BYTES = 5L * 1024 * 1024;
    private static final Set<String> MEDIA_TYPES = Set.of("image/png", "image/webp", "font/woff2", "application/json");
    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Path assetRoot;

    public LocalObjectStorage(
            JdbcTemplate jdbc,
            Clock clock,
            @Value("${minduel.storage.asset-directory:${java.io.tmpdir}/minduel-assets}") String assetDirectory) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.assetRoot = Path.of(assetDirectory).toAbsolutePath().normalize();
    }

    @Transactional
    public StoredAsset approve(UUID id, String objectKey, String mediaType, InputStream content, Instant expiresAt)
            throws IOException {
        if (!MEDIA_TYPES.contains(mediaType)) throw new IllegalArgumentException("Unsupported asset media type");
        Instant now = clock.instant();
        if (expiresAt != null && !expiresAt.isAfter(now))
            throw new IllegalArgumentException("Asset expiry must be future");
        Path target = resolveUnderRoot(objectKey);
        Files.createDirectories(target.getParent());
        ensureRealParentWithinRoot(target);
        Path temporary = Files.createTempFile(assetRoot, "asset-", ".pending");
        boolean installed = false;
        try {
            long size = Files.copy(content, temporary, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            if (size < 1 || size > MAX_ASSET_BYTES) throw new IllegalArgumentException("Asset size is outside policy");
            String sha256 = digest(temporary);
            Files.move(temporary, target);
            installed = true;
            registerRollbackCleanup(target);
            jdbc.update(
                    "INSERT INTO minduel.approved_static_asset(id,object_key,media_type,byte_size,sha256,approved_at,expires_at) "
                            + "VALUES (?,?,?,?,?,?,?)",
                    id,
                    objectKey,
                    mediaType,
                    size,
                    sha256,
                    java.sql.Timestamp.from(now),
                    expiresAt == null ? null : java.sql.Timestamp.from(expiresAt));
            return new StoredAsset(id, target, mediaType, size, sha256, expiresAt);
        } catch (RuntimeException | IOException failure) {
            if (installed) Files.deleteIfExists(target);
            throw failure;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    @Transactional(readOnly = true)
    public StoredAsset approved(UUID id) {
        return jdbc.query(
                "SELECT object_key,media_type,byte_size,sha256,expires_at FROM minduel.approved_static_asset "
                        + "WHERE id=? AND (expires_at IS NULL OR expires_at>?)",
                rs -> {
                    if (!rs.next()) throw new AssetNotAvailableException();
                    Path path = resolveUnderRoot(rs.getString(1));
                    if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        throw new AssetNotAvailableException();
                    ensureRealParentWithinRoot(path);
                    java.sql.Timestamp expires = rs.getTimestamp(5);
                    return new StoredAsset(
                            id,
                            path,
                            rs.getString(2),
                            rs.getLong(3),
                            rs.getString(4),
                            expires == null ? null : expires.toInstant());
                },
                id,
                java.sql.Timestamp.from(clock.instant()));
    }

    @Transactional
    public int purgeExpired() {
        var rows = jdbc.queryForList(
                "SELECT id,object_key FROM minduel.approved_static_asset WHERE expires_at<=?",
                java.sql.Timestamp.from(clock.instant()));
        int removed = 0;
        for (var row : rows) {
            try {
                Files.deleteIfExists(resolveUnderRoot((String) row.get("object_key")));
                removed += jdbc.update("DELETE FROM minduel.approved_static_asset WHERE id=?", row.get("id"));
            } catch (IOException failure) {
                throw new IllegalStateException("Unable to purge expired asset", failure);
            }
        }
        return removed;
    }

    private Path resolveUnderRoot(String objectKey) {
        if (objectKey == null || !objectKey.matches("[A-Za-z0-9][A-Za-z0-9._/-]{0,254}")) {
            throw new IllegalArgumentException("Invalid object key");
        }
        Path resolved = assetRoot.resolve(objectKey).normalize();
        if (!resolved.startsWith(assetRoot)) throw new IllegalArgumentException("Object key escapes storage root");
        return resolved;
    }

    private void ensureRealParentWithinRoot(Path target) {
        try {
            Path realRoot = assetRoot.toRealPath();
            Path realParent = target.getParent().toRealPath();
            if (!realParent.startsWith(realRoot)) throw new IllegalArgumentException("Asset path escapes storage root");
        } catch (IOException failure) {
            throw new AssetNotAvailableException();
        }
    }

    private static String digest(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(path)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) >= 0) digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void registerRollbackCleanup(Path target) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    try {
                        Files.deleteIfExists(target);
                    } catch (IOException ignored) {
                        // The metadata is not committed, so the file remains unreachable and is
                        // eligible for the local orphan-storage sweep.
                    }
                }
            }
        });
    }

    public record StoredAsset(UUID id, Path path, String mediaType, long byteSize, String sha256, Instant expiresAt) {}

    @ResponseStatus(HttpStatus.NOT_FOUND)
    public static final class AssetNotAvailableException extends RuntimeException {}
}
