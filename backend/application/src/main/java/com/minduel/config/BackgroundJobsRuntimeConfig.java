package com.minduel.config;

import com.minduel.battle.infrastructure.livekit.LiveKitRoomReconciler;
import com.minduel.matchmaking.application.QueueCleanupJob;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/** Leased background work required by the local topology. */
@Configuration(proxyBeanMethods = false)
class BackgroundJobsRuntimeConfig {
    @Bean
    BackgroundJobs backgroundJobs(
            DistributedJobLease leases,
            QueueCleanupJob queueCleanup,
            PrivacyNotificationRuntimeService privacy,
            LocalRetentionService retention,
            LocalObjectStorage objects,
            LiveKitRoomReconciler mediaRooms,
            StringRedisTemplate redis) {
        return new BackgroundJobs(leases, queueCleanup, privacy, retention, objects, mediaRooms, redis);
    }
}

final class BackgroundJobs {
    private static final Logger LOG = LoggerFactory.getLogger(BackgroundJobs.class);
    private static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);
    private final DistributedJobLease leases;
    private final QueueCleanupJob queueCleanup;
    private final PrivacyNotificationRuntimeService privacy;
    private final LocalRetentionService retention;
    private final LocalObjectStorage objects;
    private final LiveKitRoomReconciler mediaRooms;
    private final StringRedisTemplate redis;

    BackgroundJobs(
            DistributedJobLease leases,
            QueueCleanupJob queueCleanup,
            PrivacyNotificationRuntimeService privacy,
            LocalRetentionService retention,
            LocalObjectStorage objects,
            LiveKitRoomReconciler mediaRooms,
            StringRedisTemplate redis) {
        this.leases = leases;
        this.queueCleanup = queueCleanup;
        this.privacy = privacy;
        this.retention = retention;
        this.objects = objects;
        this.mediaRooms = mediaRooms;
        this.redis = redis;
    }

    @Scheduled(fixedDelayString = "${minduel.jobs.presence-cleanup-delay:PT15S}")
    void cleanStalePresenceAndQueueMemberships() {
        leases.run("presence-cleanup", () -> queueCleanup.run());
    }

    @Scheduled(fixedDelayString = "${minduel.jobs.idempotency-cleanup-delay:PT1H}")
    void repairIdempotencyExpiry() {
        leases.run("idempotency-cleanup", this::expireOrphanedIdempotencyKeys);
    }

    @Scheduled(fixedDelayString = "${minduel.jobs.export-generation-delay:PT2S}")
    void generateExports() {
        leases.run("privacy-export-generation", privacy::processPendingExports);
    }

    @Scheduled(fixedDelayString = "${minduel.jobs.deletion-delay:PT1M}")
    void processDeletions() {
        leases.run("privacy-deletion", privacy::processPendingDeletions);
    }

    @Scheduled(fixedDelayString = "${minduel.jobs.retention-delay:PT1H}")
    void applyRetention() {
        leases.run("privacy-export-retention", privacy::purgeExpiredExportArtifacts);
        leases.run("purpose-specific-retention", retention::apply);
        leases.run("approved-asset-retention", objects::purgeExpired);
    }

    @Scheduled(fixedDelayString = "${minduel.jobs.media-reconciliation-delay:PT30S}")
    void reconcileMediaRooms() {
        leases.run("media-room-reconciliation", () -> mediaRooms.reconcile());
    }

    private void expireOrphanedIdempotencyKeys() {
        int repaired = 0;
        ScanOptions options =
                ScanOptions.scanOptions().match("rest-idempotency:*").count(500).build();
        try (Cursor<String> keys = redis.scan(options)) {
            while (keys.hasNext()) {
                String key = keys.next();
                Long ttl = redis.getExpire(key);
                if (ttl != null && ttl < 0 && Boolean.TRUE.equals(redis.expire(key, IDEMPOTENCY_TTL))) {
                    repaired++;
                }
            }
        }
        if (repaired > 0) LOG.warn("Repaired missing idempotency TTLs count={}", repaired);
    }
}
