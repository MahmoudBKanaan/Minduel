package com.minduel.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.audit.domain.AuditEvent;
import com.minduel.audit.domain.AuditEventRepository;
import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.infrastructure.token.AccessTokenService;
import com.minduel.notification.application.DeletePushTokenCommand;
import com.minduel.notification.application.DeletePushTokenResult;
import com.minduel.notification.application.DeletePushTokenUseCase;
import com.minduel.notification.application.GetNotificationPreferencesQuery;
import com.minduel.notification.application.GetNotificationPreferencesUseCase;
import com.minduel.notification.application.NotificationPreferencesResult;
import com.minduel.notification.application.ObjectForbiddenException;
import com.minduel.notification.application.PatchNotificationPreferencesCommand;
import com.minduel.notification.application.RegisterPushTokenCommand;
import com.minduel.notification.application.RegisterPushTokenResult;
import com.minduel.notification.application.RegisterPushTokenUseCase;
import com.minduel.notification.application.StateConflictException;
import com.minduel.notification.application.UpdateNotificationPreferencesUseCase;
import com.minduel.notification.application.UpdatedNotificationPreferencesResult;
import com.minduel.notification.domain.NotificationPreference;
import com.minduel.notification.domain.NotificationPreferenceRepository;
import com.minduel.notification.domain.PushToken;
import com.minduel.notification.domain.PushTokenRepository;
import com.minduel.privacy.application.DeletionStatusResult;
import com.minduel.privacy.application.ExportStatusResult;
import com.minduel.privacy.application.GetDeletionStatusQuery;
import com.minduel.privacy.application.GetDeletionStatusUseCase;
import com.minduel.privacy.application.GetExportStatusQuery;
import com.minduel.privacy.application.GetExportStatusUseCase;
import com.minduel.privacy.application.RequestDeletionCommand;
import com.minduel.privacy.application.RequestDeletionResult;
import com.minduel.privacy.application.RequestDeletionUseCase;
import com.minduel.privacy.application.RequestExportCommand;
import com.minduel.privacy.application.RequestExportResult;
import com.minduel.privacy.application.RequestExportUseCase;
import com.minduel.privacy.domain.DeletionTombstone;
import com.minduel.privacy.domain.DeletionTombstoneRepository;
import com.minduel.privacy.domain.PrivacyRequest;
import com.minduel.privacy.domain.PrivacyRequestRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authoritative local runtime for privacy and participant notification operations. */
@Service
public class PrivacyNotificationRuntimeService
        implements RequestExportUseCase,
                GetExportStatusUseCase,
                RequestDeletionUseCase,
                GetDeletionStatusUseCase,
                GetNotificationPreferencesUseCase,
                UpdateNotificationPreferencesUseCase,
                RegisterPushTokenUseCase,
                DeletePushTokenUseCase {
    private static final Duration DELETION_RECOVERY = Duration.ofDays(7);
    private static final Duration RECENT_AUTHENTICATION = Duration.ofMinutes(10);
    private static final org.slf4j.Logger LOG =
            org.slf4j.LoggerFactory.getLogger(PrivacyNotificationRuntimeService.class);

    private final PrivacyRequestRepository privacyRequests;
    private final DeletionTombstoneRepository tombstones;
    private final NotificationPreferenceRepository preferences;
    private final PushTokenRepository pushTokens;
    private final DeviceRepository devices;
    private final IdentityCryptoPort crypto;
    private final AccessTokenService accessTokens;
    private final AuditEventRepository audit;
    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final HttpServletRequest request;
    private final Clock clock;
    private final Path exportDirectory;
    private final Duration exportLifetime;
    private final URI publicApiBase;

    public PrivacyNotificationRuntimeService(
            PrivacyRequestRepository privacyRequests,
            DeletionTombstoneRepository tombstones,
            NotificationPreferenceRepository preferences,
            PushTokenRepository pushTokens,
            DeviceRepository devices,
            IdentityCryptoPort crypto,
            AccessTokenService accessTokens,
            AuditEventRepository audit,
            JdbcTemplate jdbc,
            StringRedisTemplate redis,
            ObjectMapper mapper,
            HttpServletRequest request,
            Clock clock,
            @Value("${minduel.privacy.export-directory:${java.io.tmpdir}/minduel-exports}") String exportDirectory,
            @Value("${minduel.retention.exports:PT24H}") Duration exportLifetime,
            @Value("${minduel.privacy.public-api-base:https://api.minduel.local}") URI publicApiBase) {
        this.privacyRequests = privacyRequests;
        this.tombstones = tombstones;
        this.preferences = preferences;
        this.pushTokens = pushTokens;
        this.devices = devices;
        this.crypto = crypto;
        this.accessTokens = accessTokens;
        this.audit = audit;
        this.jdbc = jdbc;
        this.redis = redis;
        this.mapper = mapper;
        this.request = request;
        this.clock = clock;
        this.exportDirectory = Path.of(exportDirectory).toAbsolutePath().normalize();
        if (exportLifetime.isZero() || exportLifetime.isNegative())
            throw new IllegalArgumentException("minduel.retention.exports must be positive");
        this.exportLifetime = exportLifetime;
        this.publicApiBase = publicApiBase;
    }

    @Override
    @Transactional
    public RequestExportResult requestOwnedExportAfterRecentAuthenticationIdempotently(
            RequestExportCommand command, com.minduel.privacy.application.ActorContext actor) {
        UUID accountId = actor.accountId().orElseThrow();
        verifyRecentAuthentication(command.recentAuthenticationToken(), accountId);
        Optional<PrivacyRequest> replay = replayPrivacy(accountId, "export", command.idempotencyKey());
        if (replay.isPresent()) return exportRequested(replay.get());

        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        PrivacyRequest created = privacyRequests.submit(new PrivacyRequest(
                UUID.randomUUID(), accountId, "EXPORT", "REQUESTED", now, now, null, null, null, List.of(), 0));
        rememberPrivacy(accountId, "export", command.idempotencyKey(), created.id());
        writeAudit(actor.correlationId(), accountId, "PRIVACY_EXPORT_REQUESTED", created.id(), Map.of());
        return exportRequested(created);
    }

    @Override
    @Transactional(readOnly = true)
    public ExportStatusResult getOwnedRequestOrLatest(
            GetExportStatusQuery query, com.minduel.privacy.application.ActorContext actor) {
        UUID accountId = actor.accountId().orElseThrow();
        PrivacyRequest found = query.requestId() == null
                ? privacyRequests.findAccountRequests(accountId).stream()
                        .filter(value -> "EXPORT".equals(value.type()))
                        .findFirst()
                        .orElseThrow(com.minduel.privacy.application.ObjectForbiddenException::new)
                : privacyRequests
                        .findById(query.requestId())
                        .filter(value -> value.accountId().equals(accountId) && "EXPORT".equals(value.type()))
                        .orElseThrow(com.minduel.privacy.application.ObjectForbiddenException::new);
        ExportStatusResult.Status status = ExportStatusResult.Status.valueOf(found.status());
        URI download = status == ExportStatusResult.Status.READY
                ? publicApiBase.resolve("/v1/privacy/export/" + found.id() + "/download")
                : null;
        return new ExportStatusResult(found.id(), status, utc(found.requestedAt()), utc(found.expiresAt()), download);
    }

    @Override
    @Transactional
    public RequestDeletionResult requestOwnedDeletionAfterRecentAuthenticationIdempotently(
            RequestDeletionCommand command, com.minduel.privacy.application.ActorContext actor) {
        UUID accountId = actor.accountId().orElseThrow();
        verifyRecentAuthentication(command.recentAuthenticationToken(), accountId);
        Optional<PrivacyRequest> replay = replayPrivacy(accountId, "deletion", command.idempotencyKey());
        if (replay.isPresent()) return deletionRequested(replay.get());
        privacyRequests.findActiveDeletion(accountId).ifPresent(value -> {
            throw new com.minduel.privacy.application.StateConflictException();
        });

        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        PrivacyRequest created = privacyRequests.submit(new PrivacyRequest(
                UUID.randomUUID(),
                accountId,
                "DELETION",
                "REQUESTED",
                now,
                now.plus(DELETION_RECOVERY),
                null,
                null,
                null,
                List.of(),
                0));
        rememberPrivacy(accountId, "deletion", command.idempotencyKey(), created.id());
        writeAudit(actor.correlationId(), accountId, "ACCOUNT_DELETION_REQUESTED", created.id(), Map.of());
        return deletionRequested(created);
    }

    @Transactional
    public void processPendingExports() {
        privacyRequests.findDueQueue("REQUESTED", clock.instant()).stream()
                .filter(value -> "EXPORT".equals(value.type()))
                .limit(25)
                .forEach(value -> assembleExport(value, UUID.randomUUID()));
    }

    @Transactional
    public void processPendingDeletions() {
        privacyRequests.findDueQueue("REQUESTED", clock.instant()).stream()
                .filter(value -> "DELETION".equals(value.type()))
                .limit(25)
                .forEach(value -> orchestrateDeletion(value, UUID.randomUUID()));
    }

    @Transactional
    public void purgeExpiredExportArtifacts() {
        Instant now = clock.instant();
        List<Map<String, Object>> expired = jdbc.queryForList(
                "SELECT id,export_object_key,version FROM minduel.privacy_request "
                        + "WHERE type='EXPORT' AND status='READY' AND expires_at<=? "
                        + "ORDER BY expires_at LIMIT 100 FOR UPDATE SKIP LOCKED",
                java.sql.Timestamp.from(now));
        for (Map<String, Object> row : expired) {
            UUID id = (UUID) row.get("id");
            String objectKey = (String) row.get("export_object_key");
            Path artifact = exportDirectory.resolve(objectKey).normalize();
            if (!artifact.startsWith(exportDirectory)) {
                throw new IllegalStateException("Stored export path escapes the export directory");
            }
            try {
                Files.deleteIfExists(artifact);
            } catch (IOException failure) {
                LOG.warn("Expired export artifact could not be removed requestId={}", id, failure);
                continue;
            }
            Number version = (Number) row.get("version");
            privacyRequests.transition(id, version.longValue(), "READY", "EXPIRED", now, objectKey, now, List.of());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public DeletionStatusResult getOwnedDeletionStatus(
            GetDeletionStatusQuery query, com.minduel.privacy.application.ActorContext actor) {
        UUID accountId = actor.accountId().orElseThrow();
        return privacyRequests.findAccountRequests(accountId).stream()
                .filter(value -> "DELETION".equals(value.type()))
                .findFirst()
                .map(value -> new DeletionStatusResult(
                        value.id(),
                        DeletionStatusResult.Status.valueOf(value.status()),
                        value.retainedScope(),
                        utc(value.completedAt())))
                .orElseGet(() -> new DeletionStatusResult(null, DeletionStatusResult.Status.NONE, List.of(), null));
    }

    @Override
    @Transactional
    public NotificationPreferencesResult getOwnedPreferences(
            GetNotificationPreferencesQuery query, com.minduel.notification.application.ActorContext actor) {
        NotificationPreference value = getOrCreatePreferences(actor.accountId().orElseThrow());
        return preferenceResult(value);
    }

    @Override
    @Transactional
    public UpdatedNotificationPreferencesResult updateOwnedPreferencesIdempotently(
            PatchNotificationPreferencesCommand command, com.minduel.notification.application.ActorContext actor) {
        UUID accountId = actor.accountId().orElseThrow();
        if (!command.accountSecurity()) throw new IllegalArgumentException("Security notifications are mandatory");
        String key = idempotencyKey(accountId, "notification-preferences", command.idempotencyKey());
        String replay = redis.opsForValue().get(key);
        if (replay != null)
            return updated(preferences.findByAccountId(accountId).orElseThrow());
        getOrCreatePreferences(accountId);
        if (!preferences.update(
                accountId,
                command.expectedVersion(),
                command.match(),
                true,
                command.moderation(),
                command.operations(),
                command.marketing())) throw new StateConflictException();
        NotificationPreference updated = preferences.findByAccountId(accountId).orElseThrow();
        redis.opsForValue().set(key, Long.toString(updated.version()), Duration.ofHours(24));
        writeAudit(actor.correlationId(), accountId, "NOTIFICATION_PREFERENCES_UPDATED", accountId, Map.of());
        return updated(updated);
    }

    @Override
    @Transactional
    public RegisterPushTokenResult registerForOwnedDeviceIdempotently(
            RegisterPushTokenCommand command, com.minduel.notification.application.ActorContext actor) {
        UUID accountId = actor.accountId().orElseThrow();
        if (devices.findOwnedDevice(accountId, command.deviceId()).isEmpty()) throw new ObjectForbiddenException();
        String key = idempotencyKey(accountId, "push-token", command.idempotencyKey());
        String replay = redis.opsForValue().get(key);
        if (replay != null) return new RegisterPushTokenResult(true, UUID.fromString(replay));
        byte[] lookup = crypto.hashToken("push-token\0" + command.token());
        Optional<PushToken> existing =
                pushTokens.findByProviderAndLookupHash(command.provider().name(), lookup);
        if (existing.isPresent()) {
            PushToken token = existing.get();
            if (!token.accountId().equals(accountId) || !token.deviceId().equals(command.deviceId())) {
                throw new ObjectForbiddenException();
            }
            pushTokens.touch(token.id(), clock.instant());
            redis.opsForValue().set(key, token.id().toString(), Duration.ofHours(24));
            return new RegisterPushTokenResult(true, token.id());
        }
        Instant now = clock.instant();
        PushToken stored = pushTokens.register(new PushToken(
                UUID.randomUUID(),
                accountId,
                command.deviceId(),
                command.provider().name(),
                crypto.encryptEmail("push-token\0" + command.token()),
                lookup,
                command.appVersion(),
                now,
                now,
                null));
        redis.opsForValue().set(key, stored.id().toString(), Duration.ofHours(24));
        return new RegisterPushTokenResult(true, stored.id());
    }

    @Override
    @Transactional
    public DeletePushTokenResult deleteOwnedTokenIdempotently(
            DeletePushTokenCommand command, com.minduel.notification.application.ActorContext actor) {
        UUID accountId = actor.accountId().orElseThrow();
        PushToken token = pushTokens.findById(command.tokenId()).orElseThrow(ObjectForbiddenException::new);
        if (!token.accountId().equals(accountId)) throw new ObjectForbiddenException();
        return new DeletePushTokenResult(pushTokens.invalidate(token.id(), clock.instant()));
    }

    @Transactional(readOnly = true)
    public Path ownedExportArtifact(UUID requestId, UUID accountId) {
        PrivacyRequest value = privacyRequests
                .findById(requestId)
                .filter(item -> item.accountId().equals(accountId)
                        && "EXPORT".equals(item.type())
                        && "READY".equals(item.status())
                        && item.expiresAt() != null
                        && item.expiresAt().isAfter(clock.instant()))
                .orElseThrow(com.minduel.privacy.application.ObjectForbiddenException::new);
        Path artifact = exportDirectory.resolve(value.exportObjectKey()).normalize();
        if (!artifact.startsWith(exportDirectory) || !Files.isRegularFile(artifact)) {
            throw new com.minduel.privacy.application.StateConflictException();
        }
        return artifact;
    }

    private void assembleExport(PrivacyRequest value, UUID correlationId) {
        if (!privacyRequests.transition(
                value.id(), value.version(), "REQUESTED", "PROCESSING", null, null, null, List.of())) {
            throw new com.minduel.privacy.application.StateConflictException();
        }
        String filename = value.id() + ".json.zip";
        try {
            Files.createDirectories(exportDirectory);
            Path target = exportDirectory.resolve(filename).normalize();
            if (!target.startsWith(exportDirectory)) throw new IOException("Invalid export path");
            Map<String, Object> document = new LinkedHashMap<>();
            document.put("schemaVersion", 1);
            document.put("generatedAt", clock.instant().toString());
            document.put(
                    "account",
                    rows("SELECT id,status,created_at,updated_at FROM minduel.account WHERE id=?", value.accountId()));
            document.put(
                    "emailAccount",
                    jdbc.query(
                            "SELECT email_ciphertext,name_ciphertext,sex,age_band,created_at FROM minduel.email_password_credential WHERE account_id=?",
                            (rs, row) -> Map.of(
                                    "email",
                                    crypto.decryptEmail(rs.getBytes("email_ciphertext")),
                                    "name",
                                    crypto.decryptEmail(rs.getBytes("name_ciphertext")),
                                    "sex",
                                    rs.getString("sex"),
                                    "ageBand",
                                    rs.getString("age_band"),
                                    "createdAt",
                                    rs.getTimestamp("created_at").toInstant().toString()),
                            value.accountId()));
            document.put(
                    "profile",
                    rows(
                            "SELECT account_id,alias,avatar_id,language,bio,country_band,education_band,created_at,updated_at FROM minduel.participant_profile WHERE account_id=?",
                            value.accountId()));
            document.put("avatarImages", rows("SELECT avatar_id,encode(image_bytes,'base64') AS jpeg_base64,created_at FROM minduel.profile_avatar_image WHERE account_id=?", value.accountId()));
            document.put(
                    "consents",
                    rows(
                            "SELECT c.consent_type,c.decision,p.version AS policy_version,c.recorded_at FROM minduel.consent_record c LEFT JOIN minduel.policy_document p ON p.id=c.policy_document_id WHERE c.account_id=? ORDER BY c.recorded_at",
                            value.accountId()));
            document.put(
                    "assessmentProgress",
                    rows(
                            "SELECT id,status,started_at,completed_at FROM minduel.assessment_progress WHERE account_id=?",
                            value.accountId()));
            document.put(
                    "battles",
                    rows(
                            "SELECT battle_id,seat,joined_at,left_at FROM minduel.battle_participant WHERE account_id=?",
                            value.accountId()));
            document.put(
                    "reports",
                    rows(
                            "SELECT id,battle_id,reason_code,severity,created_at,status FROM minduel.report WHERE reporter_account_id=?",
                            value.accountId()));
            document.put(
                    "blocks",
                    rows(
                            "SELECT id,blocked_account_id,context_type,context_id,created_at,removed_at FROM minduel.block_edge WHERE blocker_account_id=?",
                            value.accountId()));
            document.put(
                    "notificationPreferences",
                    rows(
                            "SELECT match_enabled,security_enabled,moderation_enabled,operations_enabled,marketing_enabled,updated_at FROM minduel.notification_preference WHERE account_id=?",
                            value.accountId()));
            try (OutputStream output = Files.newOutputStream(target);
                    ZipOutputStream zip = new ZipOutputStream(output)) {
                zip.putNextEntry(new ZipEntry("minduel-export.json"));
                zip.write(mapper.writeValueAsBytes(document));
                zip.closeEntry();
            }
            Instant completed = clock.instant();
            if (!privacyRequests.transition(
                    value.id(),
                    1,
                    "PROCESSING",
                    "READY",
                    completed,
                    filename,
                    completed.plus(exportLifetime),
                    List.of())) {
                throw new com.minduel.privacy.application.StateConflictException();
            }
            writeAudit(
                    correlationId, value.accountId(), "PRIVACY_EXPORT_READY", value.id(), Map.of("artifact", filename));
        } catch (IOException exception) {
            privacyRequests.transition(value.id(), 1, "PROCESSING", "FAILED", clock.instant(), null, null, List.of());
            throw new IllegalStateException("Unable to assemble local privacy export", exception);
        }
    }

    private void orchestrateDeletion(PrivacyRequest value, UUID correlationId) {
        Instant now = clock.instant();
        java.sql.Timestamp sqlNow = java.sql.Timestamp.from(now);
        if (!privacyRequests.transition(value.id(), 0, "REQUESTED", "RESTRICTED", null, null, null, List.of())) {
            throw new com.minduel.privacy.application.StateConflictException();
        }
        deletionJdbc(
                "push tokens",
                "UPDATE minduel.push_token SET invalidated_at=? WHERE account_id=? AND invalidated_at IS NULL",
                sqlNow,
                value.accountId());
        deletionJdbc(
                "sessions",
                "UPDATE minduel.session SET revoked_at=? WHERE account_id=? AND revoked_at IS NULL",
                sqlNow,
                value.accountId());
        deletionJdbc(
                "devices",
                "UPDATE minduel.device SET revoked_at=? WHERE account_id=? AND revoked_at IS NULL",
                sqlNow,
                value.accountId());
        deletionJdbc(
                "email challenges",
                "DELETE FROM minduel.email_verification_challenge WHERE email_hash IN (SELECT email_hash FROM minduel.email_password_credential WHERE account_id=?)",
                value.accountId());
        deletionJdbc(
                "email credentials",
                "DELETE FROM minduel.email_password_credential WHERE account_id=?",
                value.accountId());
        UUID analyticsPseudonym = UUID.nameUUIDFromBytes(crypto.hashToken("analytics\0" + value.accountId()));
        deletionJdbc("profile_avatar", "DELETE FROM minduel.profile_avatar_image WHERE account_id=?", value.accountId());
        deletionJdbc("analytics", "DELETE FROM minduel.analytics_event WHERE account_pseudonym=?", analyticsPseudonym);
        redis.delete(List.of(
                "account-live-context:" + value.accountId(),
                "presence:" + value.accountId(),
                "queue:account:" + value.accountId(),
                "livekit:grant:" + value.accountId()));
        redis.convertAndSend("minduel:identity:revoke", value.accountId().toString());
        redis.convertAndSend("minduel:livekit:revoke", value.accountId().toString());
        deletionJdbc(
                "account",
                "UPDATE minduel.account SET status='DELETED',deletion_requested_at=?,deleted_at=?,version=version+1 WHERE id=?",
                java.sql.Timestamp.from(value.requestedAt()),
                sqlNow,
                value.accountId());
        tombstones.record(new DeletionTombstone(
                UUID.randomUUID(),
                crypto.hashToken("deleted-account\0" + value.accountId()),
                value.id(),
                now,
                null,
                "USER_REQUEST"));
        privacyRequests.transition(value.id(), 1, "RESTRICTED", "PROCESSING", null, null, null, List.of());
        List<String> retained = List.of("deletion tombstone", "mandatory audit records", "legal or safety holds");
        if (!privacyRequests.transition(value.id(), 2, "PROCESSING", "COMPLETED", now, null, null, retained)) {
            throw new com.minduel.privacy.application.StateConflictException();
        }
        writeAudit(
                correlationId,
                value.accountId(),
                "ACCOUNT_DELETION_COMPLETED",
                value.id(),
                Map.of("retainedScope", retained));
    }

    private void deletionJdbc(String step, String sql, Object... arguments) {
        try {
            jdbc.update(sql, arguments);
        } catch (DataAccessException failure) {
            LOG.error("Account deletion database step failed: {}", step, failure);
            throw failure;
        }
    }

    private NotificationPreference getOrCreatePreferences(UUID accountId) {
        return preferences.findByAccountId(accountId).orElseGet(() -> {
            try {
                return preferences.create(
                        new NotificationPreference(accountId, true, true, true, true, false, 0, clock.instant()));
            } catch (DataIntegrityViolationException race) {
                return preferences.findByAccountId(accountId).orElseThrow(() -> race);
            }
        });
    }

    private List<Map<String, Object>> rows(String sql, UUID accountId) {
        return jdbc.queryForList(sql, accountId);
    }

    private void verifyRecentAuthentication(String token, UUID accountId) {
        try {
            AccessTokenService.AccessTokenClaims claims = accessTokens.verify(token);
            Object principal = request.getAttribute(AccessTokenAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
            if (!claims.accountId().equals(accountId)
                    || !(principal instanceof AuthenticatedPrincipal authenticated)
                    || !authenticated.accountId().equals(accountId)
                    || authenticated.authenticatedAt().isBefore(clock.instant().minus(RECENT_AUTHENTICATION))) {
                throw new com.minduel.privacy.application.AuthenticationFailureException();
            }
        } catch (AccessTokenService.TokenException | IllegalArgumentException exception) {
            throw new com.minduel.privacy.application.AuthenticationFailureException();
        }
    }

    private Optional<PrivacyRequest> replayPrivacy(UUID accountId, String operation, String key) {
        String requestId = redis.opsForValue().get(idempotencyKey(accountId, operation, key));
        if (requestId == null) return Optional.empty();
        return privacyRequests.findById(UUID.fromString(requestId)).filter(value -> value.accountId()
                .equals(accountId));
    }

    private void rememberPrivacy(UUID accountId, String operation, String key, UUID requestId) {
        redis.opsForValue().set(idempotencyKey(accountId, operation, key), requestId.toString(), Duration.ofDays(7));
    }

    private static String idempotencyKey(UUID accountId, String operation, String key) {
        return "rest-idempotency:" + accountId + ':' + operation + ':' + key;
    }

    private void writeAudit(
            UUID correlationId, UUID actorId, String action, UUID objectId, Map<String, Object> metadata) {
        audit.append(new AuditEvent(
                UUID.randomUUID(),
                "PARTICIPANT",
                actorId,
                action,
                "PRIVACY_REQUEST",
                objectId,
                "participant-privacy",
                "SUCCESS",
                correlationId,
                metadata,
                clock.instant()));
    }

    private static RequestExportResult exportRequested(PrivacyRequest request) {
        return new RequestExportResult(request.id(), RequestExportResult.Status.REQUESTED, utc(request.requestedAt()));
    }

    private static RequestDeletionResult deletionRequested(PrivacyRequest request) {
        return new RequestDeletionResult(
                request.id(), RequestDeletionResult.Status.REQUESTED, utc(request.requestedAt()), utc(request.dueAt()));
    }

    private static NotificationPreferencesResult preferenceResult(NotificationPreference value) {
        return new NotificationPreferencesResult(
                value.matchEnabled(),
                value.securityEnabled(),
                value.moderationEnabled(),
                value.operationsEnabled(),
                value.marketingEnabled(),
                value.version());
    }

    private static UpdatedNotificationPreferencesResult updated(NotificationPreference value) {
        return new UpdatedNotificationPreferencesResult(
                value.matchEnabled(),
                value.securityEnabled(),
                value.moderationEnabled(),
                value.operationsEnabled(),
                value.marketingEnabled(),
                value.version());
    }

    private static OffsetDateTime utc(Instant value) {
        return value == null ? null : OffsetDateTime.ofInstant(value, ZoneOffset.UTC);
    }
}
