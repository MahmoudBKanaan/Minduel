package com.minduel.config;

import com.minduel.notification.application.port.LocalNotificationPort;
import com.minduel.notification.domain.NotificationDelivery;
import com.minduel.notification.domain.NotificationDeliveryRepository;
import com.minduel.notification.domain.NotificationPreference;
import com.minduel.notification.domain.NotificationPreferenceRepository;
import com.minduel.notification.domain.PushTokenRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Durable, external-provider-free notification delivery for local acceptance. */
@Configuration(proxyBeanMethods = false)
class LocalNotificationRuntimeConfig {
    LocalNotificationPort localNotificationPort(
            NotificationDeliveryRepository deliveries, JdbcTemplate jdbc, Clock clock) {
        return localNotificationPort(deliveries, jdbc, clock, ignored -> {});
    }

    @Bean
    LocalNotificationPort localNotificationPort(
            NotificationDeliveryRepository deliveries,
            JdbcTemplate jdbc,
            Clock clock,
            org.springframework.context.ApplicationEventPublisher events) {
        return (accountId, eventId, templateKey, language) -> {
            Optional<NotificationDelivery> replay = deliveries.findByEventAndAccount(eventId, accountId);
            if (replay.isPresent()) return receipt(replay.get());
            UUID id = UUID.randomUUID();
            Instant now = clock.instant();
            int inserted = jdbc.update(
                    "INSERT INTO minduel.notification_delivery "
                            + "(id,account_id,event_id,template_key,language,status,attempts,created_at,next_attempt_at) "
                            + "VALUES (?,?,?,?,?,'PENDING',0,?,?) "
                            + "ON CONFLICT (event_id,account_id) DO NOTHING",
                    id,
                    accountId,
                    eventId,
                    templateKey,
                    language,
                    Timestamp.from(now),
                    Timestamp.from(now));
            if (inserted == 1) {
                events.publishEvent(new NotificationWorkAvailable());
                return new LocalNotificationPort.DeliveryReceipt(id, "pending:" + id);
            }
            return receipt(deliveries
                    .findByEventAndAccount(eventId, accountId)
                    .orElseThrow(() -> new IllegalStateException("Notification idempotency winner is missing")));
        };
    }

    record NotificationWorkAvailable() {}

    @Bean
    LocalDeliveryProvider localDeliveryProvider(
            JavaMailSender mailSender,
            RuntimeProperties.Mail mail,
            @Value("${minduel.notification.local-email-recipient:}") String recipient) {
        String sink = recipient == null ? "" : recipient.trim();
        return delivery -> {
            if (sink.isEmpty()) {
                return new ProviderResult(ProviderOutcome.RECORDED, "local-record:" + delivery.id());
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mail.from());
            message.setTo(sink);
            message.setSubject(subject(delivery.templateKey(), delivery.language()));
            message.setText(body(delivery.templateKey(), delivery.language()));
            mailSender.send(message);
            return new ProviderResult(ProviderOutcome.DELIVERED, "local-email:" + delivery.id());
        };
    }

    @Bean
    NotificationDispatchJob notificationDispatchJob(
            JdbcTemplate jdbc,
            NotificationPreferenceRepository preferences,
            PushTokenRepository pushTokens,
            LocalDeliveryProvider provider,
            DistributedJobLease leases,
            RuntimeProperties.FeatureFlags flags,
            Clock clock) {
        return new NotificationDispatchJob(jdbc, preferences, pushTokens, provider, leases, flags, clock);
    }

    @Bean
    NotificationOutboxProjector notificationOutboxProjector(LocalNotificationPort notifications) {
        return new NotificationOutboxProjector(notifications);
    }

    private static LocalNotificationPort.DeliveryReceipt receipt(NotificationDelivery delivery) {
        String providerId =
                delivery.providerMessageId() == null ? "pending:" + delivery.id() : delivery.providerMessageId();
        return new LocalNotificationPort.DeliveryReceipt(delivery.id(), providerId);
    }

    private static String subject(String templateKey, String language) {
        return "ar".equals(language) ? "إشعار من Minduel" : "Minduel notification";
    }

    private static String body(String templateKey, String language) {
        String safeTemplate = templateKey.replaceAll("[^A-Za-z0-9._-]", "_");
        return "ar".equals(language)
                ? "لديك إشعار جديد في Minduel. افتح التطبيق لعرضه. النوع: " + safeTemplate
                : "You have a new Minduel notification. Open the app to view it. Type: " + safeTemplate;
    }
}

final class NotificationOutboxProjector {
    private final LocalNotificationPort notifications;

    NotificationOutboxProjector(LocalNotificationPort notifications) {
        this.notifications = notifications;
    }

    @EventListener
    void onDomainEvent(OutboxRuntimeConfig.LocalOutboxDomainEvent event) {
        String template = event.eventType().replaceAll("[^A-Za-z0-9._-]", "_");
        String language = "ar".equals(event.safePayload().get("language")) ? "ar" : "en";
        java.util.LinkedHashSet<UUID> recipients = new java.util.LinkedHashSet<>();
        addUuid(recipients, event.safePayload().get("accountId"));
        addUuid(recipients, event.safePayload().get("accountAId"));
        addUuid(recipients, event.safePayload().get("accountBId"));
        if (recipients.isEmpty()
                && java.util.Set.of("identity", "consent", "assessment", "profile", "privacy")
                        .contains(event.aggregateType())) {
            recipients.add(event.aggregateId());
        }
        recipients.forEach(accountId -> notifications.deliver(accountId, event.id(), template, language));
    }

    private static void addUuid(java.util.Set<UUID> recipients, Object raw) {
        if (raw == null) return;
        try {
            recipients.add(UUID.fromString(raw.toString()));
        } catch (IllegalArgumentException ignored) {
            // Malformed/untrusted event fields never become delivery destinations.
        }
    }
}

interface LocalDeliveryProvider {
    ProviderResult send(PendingDelivery delivery);
}

enum ProviderOutcome {
    RECORDED,
    DELIVERED,
    INVALID_TOKEN
}

record ProviderResult(ProviderOutcome outcome, String providerMessageId) {}

record PendingDelivery(UUID id, UUID accountId, String templateKey, String language, int attempts) {}

class NotificationDispatchJob {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationDispatchJob.class);
    private static final int BATCH_SIZE = 100;
    private static final int MAX_ATTEMPTS = 5;
    private static final long MIN_FALLBACK_MILLIS = 30_000;
    private static final long MAX_FALLBACK_MILLIS = 300_000;
    private final JdbcTemplate jdbc;
    private final NotificationPreferenceRepository preferences;
    private final PushTokenRepository pushTokens;
    private final LocalDeliveryProvider provider;
    private final DistributedJobLease leases;
    private final RuntimeProperties.FeatureFlags flags;
    private final Clock clock;
    private final AtomicLong fallbackDelayMillis = new AtomicLong(MIN_FALLBACK_MILLIS);
    private final AtomicLong nextFallbackAtMillis = new AtomicLong();

    NotificationDispatchJob(
            JdbcTemplate jdbc,
            NotificationPreferenceRepository preferences,
            PushTokenRepository pushTokens,
            LocalDeliveryProvider provider,
            DistributedJobLease leases,
            RuntimeProperties.FeatureFlags flags,
            Clock clock) {
        this.jdbc = jdbc;
        this.preferences = preferences;
        this.pushTokens = pushTokens;
        this.provider = provider;
        this.leases = leases;
        this.flags = flags;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${minduel.notification.dispatch-delay:PT30S}")
    void fallbackDispatch() {
        long now = System.currentTimeMillis();
        if (now < nextFallbackAtMillis.get()) return;
        dispatch();
    }

    void dispatch() {
        if (flags.notificationDeliveryEnabled()) {
            leases.run("notification-dispatch", this::dispatchClaimedBatch);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void dispatchWhenWorkArrives(LocalNotificationRuntimeConfig.NotificationWorkAvailable ignored) {
        dispatch();
    }

    @Transactional
    void dispatchClaimedBatch() {
        Instant now = clock.instant();
        List<PendingDelivery> claimed = claim(now);
        for (PendingDelivery delivery : claimed) {
            if (!permitted(delivery)) {
                finish(delivery, "SKIPPED", "preference-disabled", delivery.attempts(), null);
                continue;
            }
            try {
                ProviderResult result = provider.send(delivery);
                if (result.outcome() == ProviderOutcome.INVALID_TOKEN) {
                    invalidateTokens(delivery.accountId(), now);
                    finish(delivery, "INVALID_TOKEN", result.providerMessageId(), delivery.attempts() + 1, null);
                } else {
                    finish(delivery, "DELIVERED", result.providerMessageId(), delivery.attempts() + 1, now);
                }
            } catch (RuntimeException failure) {
                retryOrFail(delivery, now, failure);
            }
        }
        long delay = claimed.isEmpty()
                ? fallbackDelayMillis.updateAndGet(value -> Math.min(MAX_FALLBACK_MILLIS, value * 2))
                : fallbackDelayMillis.getAndSet(MIN_FALLBACK_MILLIS);
        nextFallbackAtMillis.set(System.currentTimeMillis() + delay);
    }

    List<PendingDelivery> claim(Instant now) {
        return jdbc.query(
                """
                WITH candidates AS (
                    SELECT id FROM minduel.notification_delivery
                     WHERE status='PENDING' AND COALESCE(next_attempt_at,created_at)<=?
                       AND (claimed_until IS NULL OR claimed_until<=?)
                     ORDER BY COALESCE(next_attempt_at,created_at),created_at
                     FOR UPDATE SKIP LOCKED LIMIT ?
                )
                UPDATE minduel.notification_delivery delivery
                   SET claimed_until=CAST(? AS timestamptz) + INTERVAL '30 seconds'
                  FROM candidates WHERE delivery.id=candidates.id
                RETURNING delivery.id,delivery.account_id,delivery.template_key,
                          delivery.language,delivery.attempts
                """,
                (result, row) -> pending(result),
                Timestamp.from(now),
                Timestamp.from(now),
                BATCH_SIZE,
                Timestamp.from(now));
    }

    private boolean permitted(PendingDelivery delivery) {
        NotificationPreference value =
                preferences.findByAccountId(delivery.accountId()).orElse(null);
        if (value == null) return !category(delivery.templateKey()).equals("MARKETING");
        return switch (category(delivery.templateKey())) {
            case "SECURITY" -> true;
            case "MATCH" -> value.matchEnabled();
            case "MODERATION" -> value.moderationEnabled();
            case "MARKETING" -> value.marketingEnabled();
            default -> value.operationsEnabled();
        };
    }

    private static String category(String templateKey) {
        String key = templateKey.toUpperCase(Locale.ROOT);
        if (key.startsWith("SECURITY") || key.startsWith("ACCOUNT")) return "SECURITY";
        if (key.startsWith("MATCH") || key.startsWith("BATTLE")) return "MATCH";
        if (key.startsWith("MODERATION") || key.startsWith("APPEAL")) return "MODERATION";
        if (key.startsWith("MARKETING")) return "MARKETING";
        return "OPERATIONS";
    }

    private void invalidateTokens(UUID accountId, Instant now) {
        pushTokens.findActiveByAccount(accountId).forEach(token -> pushTokens.invalidate(token.id(), now));
    }

    private void retryOrFail(PendingDelivery delivery, Instant now, RuntimeException failure) {
        int attempts = delivery.attempts() + 1;
        String code = failure.getClass().getSimpleName();
        if (code.isBlank() || code.length() > 80) code = "PROVIDER_FAILURE";
        if (attempts >= MAX_ATTEMPTS) {
            jdbc.update(
                    "UPDATE minduel.notification_delivery SET status='FAILED',attempts=?,"
                            + "last_error_code=?,claimed_until=NULL,next_attempt_at=NULL WHERE id=? AND status='PENDING'",
                    attempts,
                    code,
                    delivery.id());
            LOG.error("Local notification exhausted retries deliveryId={} code={}", delivery.id(), code);
            return;
        }
        Duration delay = Duration.ofSeconds(Math.min(300, 1L << attempts));
        jdbc.update(
                "UPDATE minduel.notification_delivery SET attempts=?,last_error_code=?,"
                        + "next_attempt_at=?,claimed_until=NULL WHERE id=? AND status='PENDING'",
                attempts,
                code,
                Timestamp.from(now.plus(delay)),
                delivery.id());
    }

    private void finish(
            PendingDelivery delivery, String status, String providerMessageId, int attempts, Instant deliveredAt) {
        jdbc.update(
                "UPDATE minduel.notification_delivery SET status=?,provider_message_id=?,attempts=?,"
                        + "delivered_at=?,next_attempt_at=NULL,claimed_until=NULL,last_error_code=NULL "
                        + "WHERE id=? AND status='PENDING'",
                status,
                providerMessageId,
                attempts,
                deliveredAt == null ? null : Timestamp.from(deliveredAt),
                delivery.id());
    }

    private static PendingDelivery pending(ResultSet row) throws SQLException {
        return new PendingDelivery(
                row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class),
                row.getString("template_key"),
                row.getString("language").trim(),
                row.getInt("attempts"));
    }
}
