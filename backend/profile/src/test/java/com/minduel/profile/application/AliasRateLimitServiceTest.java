package com.minduel.profile.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.profile.application.AliasRateLimitService.CoarseAliasCooldownView;
import com.minduel.profile.config.AliasRateLimitProperties;
import com.minduel.profile.domain.AliasHistory;
import com.minduel.profile.domain.AliasHistoryRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class AliasRateLimitServiceTest {
    private static final Instant NOW = Instant.parse("2026-07-24T12:30:00Z");

    private AtomicReference<Instant> now;
    private InMemoryHistory history;
    private AliasRateLimitService service;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        now = new AtomicReference<>(NOW);
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        history = new InMemoryHistory();
        service = new AliasRateLimitService(
                history, AliasRateLimitProperties.productionDefaults(), clock);
        accountId = UUID.randomUUID();
    }

    @Test
    void productionConfigIsThreePerThirtyDays() {
        AliasRateLimitProperties props = AliasRateLimitProperties.productionDefaults();
        assertEquals(3, props.maxChanges());
        assertEquals(Duration.ofDays(30), props.window());
    }

    @Test
    void allowsChangesUntilLimitThenExposesOnlyCoarseCooldown() {
        assertTrue(service.isChangeAllowed(accountId));
        assertTrue(service.clientView(accountId).cooldownEndsAt() == null);

        history.append(hist(accountId, NOW.minus(Duration.ofDays(10))));
        history.append(hist(accountId, NOW.minus(Duration.ofDays(5))));
        history.append(hist(accountId, NOW.minus(Duration.ofDays(1))));

        assertFalse(service.isChangeAllowed(accountId));
        CoarseAliasCooldownView view = service.clientView(accountId);
        assertTrue(view.isCoolingDown());
        Instant ends = view.cooldownEndsAt();
        // Exact release is oldest + 30d = NOW - 10d + 30d = NOW + 20d; coarsened up to next hour.
        Instant exact = NOW.minus(Duration.ofDays(10)).plus(Duration.ofDays(30));
        assertFalse(ends.isBefore(exact));
        // Must not equal fine-grained residual that would leak exact event time unless already on hour.
        assertEquals(0, ends.getEpochSecond() % 3600);

        assertThrows(ObjectForbiddenException.class, () -> service.requireChangeAllowed(accountId));
    }

    @Test
    void cooldownClearsAfterWindowWithoutExposingQuotaCounts() {
        history.append(hist(accountId, NOW.minus(Duration.ofDays(40))));
        history.append(hist(accountId, NOW.minus(Duration.ofDays(35))));
        history.append(hist(accountId, NOW.minus(Duration.ofDays(31))));
        assertTrue(service.isChangeAllowed(accountId));
        assertEquals(Optional.empty(), service.coarseCooldownEndsAt(accountId));
    }

    @Test
    void coarsenUpRoundsToHourBoundary() {
        Instant fine = Instant.parse("2026-07-24T12:17:33Z");
        Instant coarse = AliasRateLimitService.coarsenUp(fine, Duration.ofHours(1));
        assertEquals(Instant.parse("2026-07-24T13:00:00Z"), coarse);
    }

    private static AliasHistory hist(UUID accountId, Instant at) {
        return new AliasHistory(
                UUID.randomUUID(),
                accountId,
                "cipher".getBytes(StandardCharsets.UTF_8),
                "hash".getBytes(StandardCharsets.UTF_8),
                at,
                "USER_CHANGE");
    }

    static final class InMemoryHistory implements AliasHistoryRepository {
        final List<AliasHistory> rows = new ArrayList<>();

        @Override
        public AliasHistory append(AliasHistory history) {
            rows.add(history);
            return history;
        }

        @Override
        public List<AliasHistory> findRecentByAccount(UUID accountId) {
            return rows.stream().filter(h -> h.accountId().equals(accountId)).toList();
        }
    }
}
