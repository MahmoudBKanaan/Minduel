package com.minduel.config;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.common.outbox.OutboxEvent;
import com.minduel.common.outbox.OutboxPublisher;
import com.minduel.common.outbox.OutboxRepository;
import com.minduel.common.outbox.OutboxTransport;
import com.minduel.common.time.TimeProvider;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** PostgreSQL transactional outbox dispatcher with bounded retry and visible dead letters. */
@Configuration(proxyBeanMethods = false)
class OutboxRuntimeConfig {
    @Bean
    OutboxTransport localOutboxTransport(ApplicationEventPublisher events) {
        return event -> events.publishEvent(new LocalOutboxDomainEvent(
                event.id(),
                event.aggregateType(),
                event.aggregateId(),
                event.eventType(),
                event.schemaVersion(),
                event.safePayload()));
    }

    @Bean
    OutboxPublisher outboxPublisher(OutboxRepository repository, OutboxTransport transport, TimeProvider time) {
        return new OutboxPublisher(repository, transport, time);
    }

    @Bean
    OutboxDispatcher outboxDispatcher(
            OutboxPublisher publisher,
            RuntimeProperties.FeatureFlags flags,
            MeterRegistry meters,
            DistributedJobLease leases) {
        return new OutboxDispatcher(publisher, flags, meters, leases);
    }

    record LocalOutboxDomainEvent(
            UUID id,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            int schemaVersion,
            Map<String, Object> safePayload) {}
}

final class OutboxDispatcher {
    private static final Logger LOG = LoggerFactory.getLogger(OutboxDispatcher.class);
    private final OutboxPublisher publisher;
    private final RuntimeProperties.FeatureFlags flags;
    private final Counter published;
    private final Counter retried;
    private final Counter deadLettered;
    private final DistributedJobLease leases;

    OutboxDispatcher(
            OutboxPublisher publisher,
            RuntimeProperties.FeatureFlags flags,
            MeterRegistry meters,
            DistributedJobLease leases) {
        this.publisher = publisher;
        this.flags = flags;
        this.leases = leases;
        this.published = Counter.builder("minduel.outbox.published").register(meters);
        this.retried = Counter.builder("minduel.outbox.retried").register(meters);
        this.deadLettered = Counter.builder("minduel.outbox.dead.letter").register(meters);
    }

    @Scheduled(
            initialDelayString = "${minduel.outbox.initial-delay:PT2S}",
            fixedDelayString = "${minduel.outbox.poll-interval:PT1S}")
    void dispatch() {
        if (!flags.outboxDispatchEnabled()) {
            return;
        }
        leases.run("outbox-dispatch", this::dispatchBatch);
    }

    private void dispatchBatch() {
        OutboxPublisher.PublishBatchResult result = publisher.publishBatch();
        published.increment(result.published());
        retried.increment(result.retried());
        deadLettered.increment(result.deadLettered());
        if (result.deadLettered() > 0) {
            LOG.error("Outbox events dead-lettered count={} codes={}", result.deadLettered(), result.errors());
        }
    }
}

@Repository
class PostgresOutboxRepository implements OutboxRepository {
    private static final TypeReference<Map<String, Object>> PAYLOAD_TYPE = new TypeReference<>() {};
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    PostgresOutboxRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public void insert(OutboxEvent event) {
        jdbc.update(
                """
                INSERT INTO minduel.outbox_event
                    (id, aggregate_type, aggregate_id, event_type, schema_version, payload_json,
                     created_at, available_at, attempts)
                VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?, 0)
                """,
                event.id(),
                event.aggregateType(),
                event.aggregateId(),
                event.eventType(),
                event.schemaVersion(),
                json(event.safePayload()),
                Timestamp.from(event.createdAt()),
                Timestamp.from(event.availableAt()));
    }

    @Override
    @Transactional
    public List<ClaimedOutboxRow> claimUnpublished(int limit, Instant now) {
        return jdbc.query(
                """
                WITH candidates AS (
                    SELECT id
                      FROM minduel.outbox_event
                     WHERE published_at IS NULL
                       AND dead_lettered_at IS NULL
                       AND available_at <= ?
                       AND (claimed_until IS NULL OR claimed_until <= ?)
                     ORDER BY available_at, created_at
                     FOR UPDATE SKIP LOCKED
                     LIMIT ?
                )
                UPDATE minduel.outbox_event event
                   SET claimed_until = CAST(? AS timestamptz) + INTERVAL '30 seconds'
                  FROM candidates
                 WHERE event.id = candidates.id
                RETURNING event.*
                """,
                (result, row) -> map(result),
                Timestamp.from(now),
                Timestamp.from(now),
                limit,
                Timestamp.from(now));
    }

    @Override
    public void markPublished(UUID eventId, Instant publishedAt) {
        jdbc.update(
                "UPDATE minduel.outbox_event SET published_at=?, claimed_until=NULL, last_error_code=NULL WHERE id=? AND published_at IS NULL AND dead_lettered_at IS NULL",
                Timestamp.from(publishedAt),
                eventId);
    }

    @Override
    public void markRetry(UUID eventId, int attempts, Instant nextAvailableAt, String errorCode) {
        jdbc.update(
                "UPDATE minduel.outbox_event SET attempts=?, available_at=?, last_error_code=?, claimed_until=NULL WHERE id=? AND published_at IS NULL AND dead_lettered_at IS NULL",
                attempts,
                Timestamp.from(nextAvailableAt),
                errorCode,
                eventId);
    }

    @Override
    public void markDeadLetter(UUID eventId, int attempts, String errorCode, Instant deadLetteredAt) {
        jdbc.update(
                "UPDATE minduel.outbox_event SET attempts=?, last_error_code=?, dead_lettered_at=?, claimed_until=NULL WHERE id=? AND published_at IS NULL",
                attempts,
                errorCode,
                Timestamp.from(deadLetteredAt),
                eventId);
    }

    private ClaimedOutboxRow map(ResultSet row) throws SQLException {
        OutboxEvent event = new OutboxEvent(
                row.getObject("id", UUID.class),
                row.getString("aggregate_type"),
                row.getObject("aggregate_id", UUID.class),
                row.getString("event_type"),
                row.getInt("schema_version"),
                payload(row.getObject("payload_json").toString()),
                row.getTimestamp("created_at").toInstant(),
                row.getTimestamp("available_at").toInstant());
        return new ClaimedOutboxRow(event, row.getInt("attempts"));
    }

    private String json(Map<String, Object> payload) {
        try {
            return mapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Outbox payload is not serializable", exception);
        }
    }

    private Map<String, Object> payload(String json) {
        try {
            return mapper.readValue(json, PAYLOAD_TYPE);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Stored outbox payload is invalid", exception);
        }
    }
}
