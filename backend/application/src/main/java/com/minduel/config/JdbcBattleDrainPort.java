package com.minduel.config;

import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

/** PostgreSQL-backed instance drain state and authoritative battle durability check. */
@Component
final class JdbcBattleDrainPort implements BattleDrainPort {
    private static final Duration POLL_INTERVAL = Duration.ofSeconds(1);
    private final JdbcTemplate jdbc;
    private final String instanceId;

    JdbcBattleDrainPort(
            JdbcTemplate jdbc,
            @Value("${MINDUEL_INSTANCE_ID:${HOSTNAME:unknown-instance}}") String instanceId) {
        this.jdbc = jdbc;
        this.instanceId = instanceId;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void markInstanceRunning() {
        jdbc.update(
                """
                INSERT INTO minduel.application_instance(instance_id, state, started_at)
                VALUES (?, 'RUNNING', CURRENT_TIMESTAMP)
                ON CONFLICT (instance_id) DO UPDATE
                  SET state = 'RUNNING', started_at = CURRENT_TIMESTAMP,
                      draining_at = NULL, terminated_at = NULL
                """,
                instanceId);
    }

    @Override
    public void markInstanceDraining() {
        jdbc.update(
                """
                INSERT INTO minduel.application_instance(instance_id, state, started_at, draining_at)
                VALUES (?, 'DRAINING', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                ON CONFLICT (instance_id) DO UPDATE
                  SET state = 'DRAINING', draining_at = CURRENT_TIMESTAMP, terminated_at = NULL
                """,
                instanceId);
    }

    @Override
    public boolean awaitActiveBattlesDurable(Duration drainPeriod) {
        Instant deadline = Instant.now().plus(drainPeriod);
        while (Instant.now().isBefore(deadline)) {
            Durability status = durabilityStatus();
            if (status.activeBattles() == 0) {
                return status.undurableBattles() == 0;
            }
            try {
                Thread.sleep(POLL_INTERVAL.toMillis());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return durabilityStatus().undurableBattles() == 0;
    }

    Durability durabilityStatus() {
        return jdbc.queryForObject(
                """
                SELECT count(*) FILTER (WHERE b.state IN ('LOBBY','ACTIVE','SCORING')) AS active,
                       count(*) FILTER (
                         WHERE b.state IN ('LOBBY','ACTIVE','SCORING')
                           AND b.sequence > 0
                           AND NOT EXISTS (
                             SELECT 1 FROM minduel.battle_state_event e
                              WHERE e.battle_id = b.id AND e.sequence = b.sequence
                           )
                       ) AS undurable
                  FROM minduel.battle b
                """,
                (result, row) -> new Durability(result.getLong("active"), result.getLong("undurable")));
    }

    @Override
    public void markInstanceTerminated() {
        jdbc.update(
                "UPDATE minduel.application_instance SET state='TERMINATED', terminated_at=CURRENT_TIMESTAMP WHERE instance_id=? AND state='DRAINING'",
                instanceId);
    }

    record Durability(long activeBattles, long undurableBattles) {}
}
