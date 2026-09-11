package com.minduel.config;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.minduel.privacy.domain.PrivacyRequest;
import com.minduel.privacy.domain.PrivacyRequestRepository;
import com.minduel.privacy.domain.PrivacyRequestRepository.JobFailure;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
    private static final int JOB_BATCH_SIZE = 25;
    private static final org.slf4j.Logger LOG =
            org.slf4j.LoggerFactory.getLogger(PrivacyNotificationRuntimeService.class);

    private final PrivacyRequestRepository privacyRequests;
    private final NotificationPreferenceRepository preferences;
    private final PushTokenRepository pushTokens;
    private final DeviceRepository devices;
    private final IdentityCryptoPort crypto;
    private final AccessTokenService accessTokens;
    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;
    private final HttpServletRequest request;
    private final Clock clock;
    private final Path exportDirectory;
    private final Duration exportLifetime;
    private final URI publicApiBase;
    private final TransactionTemplate jobTransactions;
    private final MeterRegistry meters;

    public PrivacyNotificationRuntimeService(
            PrivacyRequestRepository privacyRequests,
            NotificationPreferenceRepository preferences,
            PushTokenRepository pushTokens,
            DeviceRepository devices,
            IdentityCryptoPort crypto,
            AccessTokenService accessTokens,
            JdbcTemplate jdbc,
            StringRedisTemplate redis,
            ObjectMapper mapper,
            HttpServletRequest request,
            Clock clock,
            PlatformTransactionManager transactionManager,
            MeterRegistry meters,
            @Value("${minduel.privacy.export-directory:${java.io.tmpdir}/minduel-exports}") String exportDirectory,
            @Value("${minduel.retention.exports:PT24H}") Duration exportLifetime,
            @Value("${minduel.privacy.public-api-base:https://api.minduel.local}") URI publicApiBase) {
        this.privacyRequests = privacyRequests;
        this.preferences = preferences;
        this.pushTokens = pushTokens;
        this.devices = devices;
        this.crypto = crypto;
        this.accessTokens = accessTokens;
        this.jdbc = jdbc;
        this.redis = redis;
        this.mapper = mapper;
        this.request = request;
        this.clock = clock;
        this.jobTransactions = new TransactionTemplate(transactionManager);
        this.jobTransactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.meters = meters;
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

    public void processPendingExports() {
        processPending("EXPORT");
    }

    public void processPendingDeletions() {
        processPending("DELETION");
    }

    private void processPending(String type) {
        for (PrivacyRequest candidate :
                privacyRequests.findDueQueue(type, "REQUESTED", clock.instant(), JOB_BATCH_SIZE)) {
            processCandidate(type, candidate);
        }
    }

    private void processCandidate(String type, PrivacyRequest candidate) {
        try {
            jobTransactions.executeWithoutResult(status -> {
                if ("EXPORT".equals(type)) {
                    assembleExport(candidate, UUID.randomUUID());
                } else {
                    orchestrateDeletion(candidate, UUID.randomUUID());
                }
            });
            jobCounter(type, "success").increment();
        } catch (OptimisticJobConflict conflict) {
            jobCounter(type, "conflict_skipped").increment();
        } catch (RuntimeException failure) {
            String errorCode = failure.getClass().getSimpleName();
            Optional<JobFailure> retry = jobTransactions.execute(status -> privacyRequests.recordJobFailure(
                    candidate.id(), candidate.version(), "REQUESTED", clock.instant(), errorCode));
            if (retry == null || retry.isEmpty()) {
                jobCounter(type, "conflict_skipped").increment();
                return;
            }
            JobFailure state = retry.get();
            jobCounter(type, state.deadLettered() ? "dead_lettered" : "retry_scheduled").increment();
            if (state.deadLettered()) {
                LOG.error(
                        "Privacy job dead-lettered after bounded retries type={} requestId={} attempts={} errorCode={}",
                        type,
                        candidate.id(),
                        state.attempts(),
                        errorCode);
            } else if (state.attempts() == 1) {
                LOG.warn(
                        "Privacy job failed; bounded retry scheduled type={} requestId={} nextAttemptAt={} errorCode={}",
                        type,
                        candidate.id(),
                        state.nextAttemptAt(),
                        errorCode);
            }
        }
    }

    private io.micrometer.core.instrument.Counter jobCounter(String type, String outcome) {
        return meters.counter("minduel.privacy.job.requests", "type", type, "outcome", outcome);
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
        PrivacyRequest processing = privacyRequests
                .transition(value.id(), value.version(), "REQUESTED", "PROCESSING", null, null, null, List.of())
                .orElseThrow(OptimisticJobConflict::new);
        String filename = value.id() + ".json.zip";
        Path target = null;
        boolean ready = false;
        try {
            Files.createDirectories(exportDirectory);
            target = exportDirectory.resolve(filename).normalize();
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
            privacyRequests
                    .transition(
                            value.id(),
                            processing.version(),
                            "PROCESSING",
                            "READY",
                            completed,
                            filename,
                            completed.plus(exportLifetime),
                            List.of())
                    .orElseThrow(OptimisticJobConflict::new);
            ready = true;
            writeAudit(
                    correlationId, value.accountId(), "PRIVACY_EXPORT_READY", value.id(), Map.of("artifact", filename));
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to assemble local privacy export", exception);
        } finally {
            if (!ready && target != null) {
                try {
                    Files.deleteIfExists(target);
                } catch (IOException cleanupFailure) {
                    LOG.debug("Incomplete privacy export artifact cleanup failed requestId={}", value.id());
                }
            }
        }
    }

    private void orchestrateDeletion(PrivacyRequest value, UUID correlationId) {
        Instant now = clock.instant();
        java.sql.Timestamp sqlNow = java.sql.Timestamp.from(now);
        PrivacyRequest restricted = privacyRequests
                .transition(value.id(), value.version(), "REQUESTED", "RESTRICTED", null, null, null, List.of())
                .orElseThrow(OptimisticJobConflict::new);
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
        jdbc.queryForObject(
                "SELECT minduel.append_deletion_tombstone(?,?,?,?,?,?)",
                Boolean.class,
                UUID.randomUUID(),
                crypto.hashToken("deleted-account\0" + value.accountId()),
                value.id(),
                Timestamp.from(now),
                null,
                "USER_REQUEST");
        PrivacyRequest processing = privacyRequests
                .transition(
                        value.id(),
                        restricted.version(),
                        "RESTRICTED",
                        "PROCESSING",
                        null,
                        null,
                        null,
                        List.of())
                .orElseThrow(OptimisticJobConflict::new);
        List<String> retained = List.of("deletion tombstone", "mandatory audit records", "legal or safety holds");
        privacyRequests
                .transition(
                        value.id(),
                        processing.version(),
                        "PROCESSING",
                        "COMPLETED",
                        now,
                        null,
                        null,
                        retained)
                .orElseThrow(OptimisticJobConflict::new);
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
        jdbc.queryForObject(
                "SELECT minduel.append_privacy_audit_event(?,?,?,?,?,CAST(? AS jsonb),?)",
                Boolean.class,
                UUID.randomUUID(),
                actorId,
                action,
                objectId,
                correlationId,
                mapper.valueToTree(metadata).toString(),
                Timestamp.from(clock.instant()));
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

    private static final class OptimisticJobConflict extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
