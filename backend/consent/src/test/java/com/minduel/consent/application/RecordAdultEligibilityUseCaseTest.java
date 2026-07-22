package com.minduel.consent.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.domain.AdultEligibility;
import com.minduel.consent.domain.AdultEligibilityRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

final class RecordAdultEligibilityUseCaseTest {
    private static final UUID CORRELATION_ID = UUID.fromString("018f6f5e-7b2c-7a41-8f6a-9d49f2d81c70");
    private static final Instant NOW = Instant.parse("2026-07-22T14:00:00Z");

    private AtomicReference<Instant> now;
    private InMemoryAdultEligibility store;
    private RecordAdultEligibilityUseCase useCase;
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
        store = new InMemoryAdultEligibility();
        useCase = new RecordAdultEligibilityUseCase(store, clock);
        accountId = UUID.randomUUID();
    }

    @Test
    void requiresAuthenticatedActor() {
        assertThrows(
                AuthenticationFailureException.class,
                () -> useCase.record(
                        validCommand(true),
                        new ActorContext(CORRELATION_ID, Optional.empty(), "127.0.0.1")));
    }

    @Test
    void storesOnlyEligibilityMethodReferenceAndExpiry() {
        RecordAdultEligibilityResult result = useCase.record(validCommand(true), authenticatedActor());
        assertEquals(accountId, result.accountId());
        assertTrue(result.eligible());
        assertEquals("PROVIDER_AGE_SIGNAL", result.verificationMethod());
        assertEquals(NOW, result.verifiedAt());
        assertEquals(Optional.of(NOW.plusSeconds(86_400)), result.expiresAt());
        assertEquals(Optional.of("provider:check:abc123"), result.evidenceReference());

        AdultEligibility stored = store.byAccount.get(accountId);
        assertEquals(result.eligible(), stored.eligible());
        assertEquals(result.verificationMethod(), stored.method());
        assertEquals(result.evidenceReference(), stored.evidenceReference());
        // Domain model intentionally has no date-of-birth field.
        assertEquals(6, AdultEligibility.class.getRecordComponents().length);
        assertTrue(java.util.Arrays.stream(AdultEligibility.class.getRecordComponents())
                .noneMatch(c -> c.getName().toLowerCase().contains("birth")
                        || c.getName().equalsIgnoreCase("dob")));
    }

    @Test
    void rejectsDateOfBirthMaterialInCommand() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RecordAdultEligibilityCommand(
                        true,
                        "PROVIDER_AGE_SIGNAL",
                        Optional.of("dob=1990-01-01"),
                        Optional.empty(),
                        "adult-eligibility-key-01"));
        assertThrows(
                IllegalArgumentException.class,
                () -> new RecordAdultEligibilityCommand(
                        true,
                        "date_of_birth_check",
                        Optional.empty(),
                        Optional.empty(),
                        "adult-eligibility-key-02"));
    }

    @Test
    void rejectsUnapprovedVerificationMethod() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new RecordAdultEligibilityCommand(
                        true,
                        "PASSPORT_SCAN_RAW",
                        Optional.empty(),
                        Optional.empty(),
                        "adult-eligibility-key-03"));
    }

    @Test
    void idempotentReplayReturnsSameOutcome() {
        RecordAdultEligibilityCommand command = validCommand(true);
        RecordAdultEligibilityResult first = useCase.record(command, authenticatedActor());
        RecordAdultEligibilityResult second = useCase.record(command, authenticatedActor());
        assertEquals(first.verifiedAt(), second.verifiedAt());
        assertEquals(1, store.establishCount);
    }

    @Test
    void replaceIfNewerUpdatesExistingRow() {
        useCase.record(validCommand(true), authenticatedActor());
        now.set(NOW.plusSeconds(30));
        RecordAdultEligibilityResult updated = useCase.record(
                new RecordAdultEligibilityCommand(
                        false,
                        "SUPPORT_VERIFIED",
                        Optional.of("case:support-99"),
                        Optional.of(NOW.plusSeconds(3_600)),
                        "adult-eligibility-key-replace"),
                authenticatedActor());
        assertFalse(updated.eligible());
        assertEquals("SUPPORT_VERIFIED", updated.verificationMethod());
        assertEquals(Optional.of("case:support-99"), updated.evidenceReference());
        assertEquals(NOW.plusSeconds(30), updated.verifiedAt());
    }

    private RecordAdultEligibilityCommand validCommand(boolean eligible) {
        return new RecordAdultEligibilityCommand(
                eligible,
                "PROVIDER_AGE_SIGNAL",
                Optional.of("provider:check:abc123"),
                Optional.of(NOW.plusSeconds(86_400)),
                "adult-eligibility-key-00");
    }

    private ActorContext authenticatedActor() {
        return new ActorContext(CORRELATION_ID, Optional.of(accountId), "203.0.113.40");
    }

    static final class InMemoryAdultEligibility implements AdultEligibilityRepository {
        final Map<UUID, AdultEligibility> byAccount = new ConcurrentHashMap<>();
        int establishCount;

        @Override
        public AdultEligibility establish(AdultEligibility eligibility) {
            if (byAccount.containsKey(eligibility.accountId())) {
                throw new IllegalStateException("duplicate");
            }
            establishCount++;
            byAccount.put(eligibility.accountId(), eligibility);
            return eligibility;
        }

        @Override
        public Optional<AdultEligibility> findByAccountId(UUID accountId) {
            return Optional.ofNullable(byAccount.get(accountId));
        }

        @Override
        public boolean isEligibleAt(UUID accountId, Instant at) {
            return findByAccountId(accountId).map(e -> e.isValidAt(at)).orElse(false);
        }

        @Override
        public boolean replaceIfNewer(AdultEligibility eligibility) {
            AdultEligibility current = byAccount.get(eligibility.accountId());
            if (current == null) {
                return false;
            }
            if (!current.verifiedAt().isBefore(eligibility.verifiedAt())) {
                return false;
            }
            byAccount.put(eligibility.accountId(), eligibility);
            return true;
        }
    }
}
