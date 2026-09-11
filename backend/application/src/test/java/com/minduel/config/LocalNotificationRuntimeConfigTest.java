package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.minduel.notification.application.port.LocalNotificationPort;
import com.minduel.notification.domain.NotificationDelivery;
import com.minduel.notification.domain.NotificationDeliveryRepository;
import com.minduel.notification.domain.NotificationPreference;
import com.minduel.notification.domain.NotificationPreferenceRepository;
import com.minduel.notification.domain.PushToken;
import com.minduel.notification.domain.PushTokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class LocalNotificationRuntimeConfigTest {
    private static final Instant NOW = Instant.parse("2026-08-09T01:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void localPortRecordsOnePendingRedactedLedgerEntryAndReplaysIt() {
        NotificationDeliveryRepository repository = mock(NotificationDeliveryRepository.class);
        UUID accountId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();
        when(repository.findByEventAndAccount(eventId, accountId))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(delivery(accountId, eventId, "PENDING")));
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        LocalNotificationPort port =
                new LocalNotificationRuntimeConfig().localNotificationPort(repository, jdbc, CLOCK);

        LocalNotificationPort.DeliveryReceipt first = port.deliver(accountId, eventId, "SECURITY.SESSION", "en");
        LocalNotificationPort.DeliveryReceipt replay = port.deliver(accountId, eventId, "SECURITY.SESSION", "en");

        verify(jdbc).update(contains("ON CONFLICT (event_id,account_id) DO NOTHING"), any(Object[].class));
        assertTrue(first.providerMessageId().startsWith("pending:"));
        assertTrue(replay.providerMessageId().startsWith("pending:"));
    }

    @Test
    void optionalMailCaptureMessageContainsOnlyGenericTemplateInformation() {
        JavaMailSender mail = mock(JavaMailSender.class);
        RuntimeProperties.Mail properties = new RuntimeProperties.Mail(
                "mail-capture", 1025, "no-reply@minduel.local", false, java.time.Duration.ofSeconds(2));
        LocalDeliveryProvider provider = new LocalNotificationRuntimeConfig()
                .localDeliveryProvider(mail, properties, "acceptance@minduel.local");

        ProviderResult result =
                provider.send(new PendingDelivery(UUID.randomUUID(), UUID.randomUUID(), "MATCH.FOUND", "en", 0));

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(message.capture());
        assertEquals(ProviderOutcome.DELIVERED, result.outcome());
        assertTrue(message.getValue().getText().contains("MATCH.FOUND"));
        assertFalse(message.getValue().getText().contains("token"));
        assertFalse(message.getValue().getText().contains("score"));
    }

    @Test
    void dispatchHonoursPreferencesWithoutCallingProvider() {
        Fixture fixture = new Fixture(new ProviderResult(ProviderOutcome.RECORDED, "unused"));
        when(fixture.preferences.findByAccountId(fixture.accountId))
                .thenReturn(Optional.of(
                        new NotificationPreference(fixture.accountId, false, true, true, true, false, 0, NOW)));

        fixture.job.dispatchClaimedBatch();

        verify(fixture.provider, never()).send(any());
        verify(fixture.jdbc).update(contains("status=?"), eq("SKIPPED"), any(), eq(0), any(), any());
    }

    @Test
    void invalidProviderTokenInvalidatesEveryActiveAccountToken() {
        Fixture fixture = new Fixture(new ProviderResult(ProviderOutcome.INVALID_TOKEN, "local-invalid"));
        PushToken token = new PushToken(
                UUID.randomUUID(),
                fixture.accountId,
                UUID.randomUUID(),
                "FCM",
                new byte[] {1},
                new byte[] {2},
                "1",
                NOW,
                NOW,
                null);
        when(fixture.pushTokens.findActiveByAccount(fixture.accountId)).thenReturn(List.of(token));

        fixture.job.dispatchClaimedBatch();

        verify(fixture.pushTokens).invalidate(token.id(), NOW);
        verify(fixture.jdbc)
                .update(contains("status=?"), eq("INVALID_TOKEN"), eq("local-invalid"), eq(1), any(), any());
    }

    @Test
    void providerFailureSchedulesBoundedRetryWithoutPersistingExceptionMessage() {
        Fixture fixture = new Fixture(new ProviderResult(ProviderOutcome.RECORDED, "unused"));
        when(fixture.provider.send(any())).thenThrow(new IllegalStateException("secret-token-and-participant-payload"));

        fixture.job.dispatchClaimedBatch();

        verify(fixture.jdbc)
                .update(
                        contains("next_attempt_at=?"),
                        eq(1),
                        eq("IllegalStateException"),
                        any(),
                        eq(fixture.pending.id()));
    }

    private static NotificationDelivery delivery(UUID accountId, UUID eventId, String status) {
        return new NotificationDelivery(
                UUID.randomUUID(), accountId, eventId, "SECURITY.SESSION", "en", status, null, 0, NOW, null);
    }

    private static final class Fixture {
        final UUID accountId = UUID.randomUUID();
        final JdbcTemplate jdbc = mock(JdbcTemplate.class);
        final NotificationPreferenceRepository preferences = mock(NotificationPreferenceRepository.class);
        final PushTokenRepository pushTokens = mock(PushTokenRepository.class);
        final LocalDeliveryProvider provider = mock(LocalDeliveryProvider.class);
        final PendingDelivery pending = new PendingDelivery(UUID.randomUUID(), accountId, "MATCH.FOUND", "en", 0);
        final NotificationDispatchJob job;

        Fixture(ProviderResult result) {
            when(provider.send(any())).thenReturn(result);
            when(preferences.findByAccountId(accountId)).thenReturn(Optional.empty());
            job =
                    new NotificationDispatchJob(
                            jdbc,
                            preferences,
                            pushTokens,
                            provider,
                            mock(DistributedJobLease.class),
                            mock(RuntimeProperties.FeatureFlags.class),
                            CLOCK) {
                        @Override
                        List<PendingDelivery> claim(Instant now) {
                            return List.of(pending);
                        }
                    };
        }
    }
}
