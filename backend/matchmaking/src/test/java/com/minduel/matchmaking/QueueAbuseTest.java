package com.minduel.matchmaking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.ActorContext;
import com.minduel.matchmaking.application.CancelQueueCommand;
import com.minduel.matchmaking.application.CancelQueueResult;
import com.minduel.matchmaking.application.CancelQueueUseCase;
import com.minduel.matchmaking.application.InMemoryQueuePorts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Accounts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.AdultPolicies;
import com.minduel.matchmaking.application.InMemoryQueuePorts.AssessmentVectors;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Boundaries;
import com.minduel.matchmaking.application.InMemoryQueuePorts.CancelIdempotency;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Churn;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Competitions;
import com.minduel.matchmaking.application.InMemoryQueuePorts.LiveContexts;
import com.minduel.matchmaking.application.InMemoryQueuePorts.MatchingConsent;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Memberships;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Protocols;
import com.minduel.matchmaking.application.InMemoryQueuePorts.RateLimits;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Regions;
import com.minduel.matchmaking.application.InMemoryQueuePorts.Sessions;
import com.minduel.matchmaking.application.JoinQueueResult;
import com.minduel.matchmaking.application.JoinRandomQueueCommand;
import com.minduel.matchmaking.application.JoinRandomQueueUseCase;
import com.minduel.matchmaking.application.QueueDeniedException;
import com.minduel.matchmaking.application.QueueJoinEligibilityService;
import com.minduel.matchmaking.application.QueueAdmissionControl;
import com.minduel.matchmaking.config.QueueRateLimitConfiguration;
import com.minduel.matchmaking.domain.QueueEligibility;
import com.minduel.matchmaking.domain.QueueEligibility.DenialReason;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Queue abuse controls (KB §16.2 / FR-054): join/cancel cooldowns and rate limits without disclosing
 * numeric thresholds to clients.
 */
final class QueueAbuseTest {
    private static final Instant NOW = Instant.parse("2026-07-19T19:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private Accounts accounts;
    private AdultPolicies adult;
    private MatchingConsent consent;
    private AssessmentVectors vectors;
    private LiveContexts live;
    private Memberships memberships;
    private RateLimits rateLimits;
    private Churn churn;
    private JoinRandomQueueUseCase join;
    private CancelQueueUseCase cancel;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        accounts = new Accounts();
        adult = new AdultPolicies();
        consent = new MatchingConsent();
        vectors = new AssessmentVectors();
        live = new LiveContexts();
        memberships = new Memberships();
        rateLimits = new RateLimits();
        churn = new Churn();
        churn.cancelCooldown = Duration.ofSeconds(30);
        QueueJoinEligibilityService eligibility = InMemoryQueuePorts.eligibility(
                accounts,
                adult,
                consent,
                vectors,
                new Protocols(),
                new Boundaries(),
                live,
                rateLimits,
                new Competitions(),
                churn);
        Sessions sessions = new Sessions();
        join = new JoinRandomQueueUseCase(
                eligibility, memberships, live, new Regions(), sessions, CLOCK);
        cancel = new CancelQueueUseCase(
                memberships, live, churn, new CancelIdempotency(), CLOCK);
        accountId = UUID.randomUUID();
        accounts.active.add(accountId);
        adult.eligible.add(accountId);
        consent.consented.add(accountId);
        vectors.complete.add(accountId);
        sessions.active.put(accountId, UUID.randomUUID());
    }

    @Test
    void cancelAppliesChurnCooldownBlockingImmediateRejoin() {
        JoinQueueResult joined = join.join(joinCommand("abuse-join-key-0001"), actor(accountId));
        assertNotNull(joined.queueMembershipId());

        CancelQueueResult cancelled =
                cancel.cancel(new CancelQueueCommand("abuse-cancel-key-0001"), actor(accountId));
        assertTrue(cancelled.cancelled());
        assertNotNull(cancelled.cooldownUntil());
        assertEquals(NOW.plusSeconds(30), cancelled.cooldownUntil().toInstant());

        QueueDeniedException denied = assertThrows(
                QueueDeniedException.class,
                () -> join.join(joinCommand("abuse-join-key-0002"), actor(accountId)));
        assertEquals(DenialReason.TEMPORARILY_RESTRICTED, denied.eligibility().reason().orElseThrow());
        assertSafeNoThresholdLeak(denied.getMessage());
        assertSafeNoThresholdLeak(denied.publicReasonCode());
    }

    @Test
    void joinRateLimitDenialDoesNotDiscloseThresholds() {
        rateLimits.admit = false;
        QueueDeniedException denied = assertThrows(
                QueueDeniedException.class,
                () -> join.join(joinCommand("abuse-join-rate-0001"), actor(accountId)));
        assertEquals(DenialReason.TEMPORARILY_RESTRICTED, denied.eligibility().reason().orElseThrow());
        assertSafeNoThresholdLeak(denied.getMessage());
        assertSafeNoThresholdLeak(denied.eligibility().publicMessage());
        // Configured KB limits must not appear in client-facing text.
        assertFalse(denied.getMessage().contains("20"));
        assertFalse(denied.getMessage().contains("10 minutes"));
        assertFalse(denied.getMessage().toLowerCase(Locale.ROOT).contains("rate limit of"));
    }

    @Test
    void configuredLimitsMatchKbButRemainServerSideOnly() {
        QueueRateLimitConfiguration limits = QueueRateLimitConfiguration.initialDefaults();
        assertEquals(20, limits.queueJoin().maxActions());
        assertEquals(Duration.ofMinutes(10), limits.queueJoinWindow());
        assertEquals(15, limits.queueCancel().maxActions());
        assertEquals(Duration.ofMinutes(10), limits.queueCancelWindow());
        assertEquals(5, limits.matchDeclineOrTimeout().maxActions());
        assertEquals(Duration.ofHours(1), limits.matchDeclineOrTimeoutWindow());

        // Public denial messages never embed these numbers.
        String restricted = QueueEligibility.denied(DenialReason.TEMPORARILY_RESTRICTED).publicMessage();
        assertSafeNoThresholdLeak(restricted);
        assertFalse(restricted.contains(Integer.toString(QueueRateLimitConfiguration.INITIAL_JOIN_MAX)));
        assertFalse(restricted.contains(Integer.toString(QueueRateLimitConfiguration.INITIAL_CANCEL_MAX)));
        assertFalse(restricted.contains(Integer.toString(QueueRateLimitConfiguration.INITIAL_DECLINE_TIMEOUT_MAX)));
    }

    @Test
    void admissionCapacityRejectionAlsoKeepsThresholdsSecret() {
        com.minduel.matchmaking.application.port.QueueDepthPort atCap =
                new com.minduel.matchmaking.application.port.QueueDepthPort() {
                    @Override
                    public long globalQueueDepth() {
                        return 50_000L;
                    }

                    @Override
                    public long partitionDepth(String partitionKey) {
                        return 0L;
                    }
                };
        QueueAdmissionControl control =
                new QueueAdmissionControl(atCap, new MatchmakingKillSwitchPortOff(), 50_000L, 5_000L);
        var rejected = control.evaluateNewJoin(
                com.minduel.matchmaking.domain.QueuePartition.random("en", "v1", "global"));
        assertFalse(rejected.admitted());
        assertEquals("TEMPORARILY_RESTRICTED", rejected.publicReasonCode());
        assertFalse(rejected.publicReasonCode().contains("50000"));
        assertFalse(rejected.publicReasonCode().contains("5000"));
        assertSafeNoThresholdLeak(rejected.publicReasonCode());
    }

    @Test
    void temporarilyRestrictedAndPairingMessagesNeverNamePeersOrThresholds() {
        for (DenialReason reason : List.of(
                DenialReason.TEMPORARILY_RESTRICTED,
                DenialReason.PAIRING_UNAVAILABLE,
                DenialReason.NOT_ALLOWED)) {
            QueueEligibility eligibility = QueueEligibility.denied(reason);
            QueueEligibility.assertSafePublicText(eligibility.publicMessage());
            assertSafeNoThresholdLeak(eligibility.publicMessage());
            assertFalse(eligibility.publicMessage().toLowerCase(Locale.ROOT).contains("account "));
            assertFalse(eligibility.publicMessage().toLowerCase(Locale.ROOT).contains("user id"));
        }
    }

    @Test
    void cancelCooldownUntilIsInstantNotPolicyDocument() {
        join.join(joinCommand("abuse-join-key-0003"), actor(accountId));
        CancelQueueResult result =
                cancel.cancel(new CancelQueueCommand("abuse-cancel-key-0003"), actor(accountId));
        // Client may receive cooldownUntil for UX timers, but not the configured max-actions policy.
        assertNotNull(result.cooldownUntil());
        String asString = result.cooldownUntil().toString();
        assertFalse(asString.toLowerCase(Locale.ROOT).contains("threshold"));
        assertFalse(asString.toLowerCase(Locale.ROOT).contains("15/10"));
    }

    private static void assertSafeNoThresholdLeak(String text) {
        assertNotNull(text);
        QueueEligibility.assertSafePublicText(text);
        String lower = text.toLowerCase(Locale.ROOT);
        assertFalse(lower.contains("threshold"));
        assertFalse(lower.contains("rate limit of"));
        assertFalse(lower.contains("max actions"));
        assertFalse(lower.contains("per 10 minutes"));
        assertFalse(lower.contains("20/10"));
        assertFalse(lower.contains("15/10"));
        assertFalse(lower.contains("5/hour"));
    }

    private static JoinRandomQueueCommand joinCommand(String key) {
        return new JoinRandomQueueCommand(
                JoinRandomQueueCommand.Language.en,
                "1",
                List.of(),
                true,
                JoinRandomQueueCommand.NetworkClass.HIGH,
                key);
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "127.0.0.1");
    }

    private static final class MatchmakingKillSwitchPortOff
            implements com.minduel.matchmaking.application.port.MatchmakingKillSwitchPort {
        @Override
        public boolean isRandomMatchDisabled() {
            return false;
        }

        @Override
        public boolean isCompetitionQueueDisabled() {
            return false;
        }
    }
}
