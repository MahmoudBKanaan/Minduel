package com.minduel.config;

import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.privacy.application.DeletionTombstoneReplayJob;
import com.minduel.privacy.domain.DeletionTombstoneRepository;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;

/** Fail-closed startup gate used only by an isolated post-restore invocation. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "minduel.restore.enabled", havingValue = "true")
class RestoreTombstoneReplayConfig {
    @Bean
    ApplicationRunner deletionTombstoneReplayRunner(
            DeletionTombstoneRepository tombstones,
            IdentityCryptoPort crypto,
            JdbcTemplate jdbc,
            StringRedisTemplate redis,
            Clock clock,
            @Value("${minduel.restore.network-access-disabled:false}") boolean networkAccessDisabled) {
        DeletionTombstoneReplayJob.ReplayTarget target = (hash, requestId) -> {
            List<UUID> matches =
                    jdbc.query("SELECT id FROM minduel.account", (rs, row) -> rs.getObject(1, UUID.class)).stream()
                            .filter(accountId ->
                                    MessageDigest.isEqual(hash, crypto.hashToken("deleted-account\0" + accountId)))
                            .toList();
            for (UUID accountId : matches) {
                var now = java.sql.Timestamp.from(clock.instant());
                jdbc.update(
                        "UPDATE minduel.session SET revoked_at=COALESCE(revoked_at,?) WHERE account_id=?",
                        now,
                        accountId);
                jdbc.update(
                        "UPDATE minduel.device SET revoked_at=COALESCE(revoked_at,?) WHERE account_id=?",
                        now,
                        accountId);
                jdbc.update(
                        "UPDATE minduel.push_token SET invalidated_at=COALESCE(invalidated_at,?) WHERE account_id=?",
                        now,
                        accountId);
                jdbc.update(
                        "UPDATE minduel.account SET status='DELETED',deleted_at=COALESCE(deleted_at,?),version=version+1 "
                                + "WHERE id=? AND status<>'DELETED'",
                        now,
                        accountId);
                redis.delete(List.of(
                        "account-live-context:" + accountId,
                        "presence:" + accountId,
                        "queue:account:" + accountId,
                        "livekit:grant:" + accountId));
            }
            boolean deletionSatisfied = matches.stream().allMatch(accountId -> {
                Integer unsafe = jdbc.queryForObject(
                        "SELECT count(*) FROM minduel.account a WHERE a.id=? AND "
                                + "(a.status<>'DELETED' OR EXISTS (SELECT 1 FROM minduel.session s "
                                + "WHERE s.account_id=a.id AND s.revoked_at IS NULL))",
                        Integer.class,
                        accountId);
                return unsafe != null && unsafe == 0;
            });
            return new DeletionTombstoneReplayJob.ReplayOutcome(deletionSatisfied);
        };
        return args -> new DeletionTombstoneReplayJob(tombstones, target, clock)
                .replayAfterRestore(true, networkAccessDisabled);
    }
}
