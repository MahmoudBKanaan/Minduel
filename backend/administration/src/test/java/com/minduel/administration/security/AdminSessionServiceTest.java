package com.minduel.administration.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.minduel.administration.infrastructure.persistence.AdminIdentityEntity;
import com.minduel.administration.infrastructure.persistence.AdminSessionEntity;
import com.minduel.administration.infrastructure.persistence.SpringDataAdminIdentityRepository;
import com.minduel.administration.infrastructure.persistence.SpringDataAdminSessionRepository;
import jakarta.persistence.LockModeType;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Lock;

class AdminSessionServiceTest {
    private static final Instant NOW = Instant.parse("2026-08-09T10:00:00Z");

    @Test
    void loginStoresOnlyHashAndIssuesOpaqueServerSession() {
        var identities = mock(SpringDataAdminIdentityRepository.class);
        var sessions = mock(SpringDataAdminSessionRepository.class);
        var identity = identity();
        var captured = new AtomicReference<AdminSessionEntity>();
        when(identities.findByIssuerAndSubject(identity.getIssuer(), identity.getSubject()))
                .thenReturn(Optional.of(identity));
        when(sessions.save(any())).thenAnswer(invocation -> {
            var value = invocation.getArgument(0, AdminSessionEntity.class);
            captured.set(value);
            return value;
        });

        var issued = service(identities, sessions).login(identity.getIssuer(), identity.getSubject(), "assertion");

        assertEquals(43, issued.token().length());
        assertEquals(identity.getId(), issued.session().administratorId());
        assertNotEquals(issued.token(), AdminSessionService.hash(issued.token()));
        assertTrue(captured.get().isActive(NOW));
    }

    @Test
    void inactivityAbsoluteExpiryRevocationAndStepUpAreServerAuthoritative() {
        var identity = identity();
        var session = new AdminSessionEntity(
                UUID.randomUUID(), identity, "a".repeat(64), NOW, NOW.plusSeconds(30), NOW.plusSeconds(90));

        assertTrue(session.isActive(NOW.plusSeconds(29)));
        session.touch(NOW.plusSeconds(20), Duration.ofSeconds(30));
        assertTrue(session.isActive(NOW.plusSeconds(49)));
        session.establishStepUp(NOW.plusSeconds(20), Duration.ofMinutes(5));
        assertEquals(NOW.plusSeconds(90), session.getStepUpExpiresAt());
        assertFalse(session.isActive(NOW.plusSeconds(90)));
        session.revoke(NOW.plusSeconds(25));
        assertFalse(session.isActive(NOW.plusSeconds(26)));
    }

    @Test
    void authenticatedRequestSerializesSessionTouchUpdates() throws NoSuchMethodException {
        var lookup = SpringDataAdminSessionRepository.class.getMethod("findByTokenHash", String.class);
        var lock = lookup.getAnnotation(Lock.class);

        assertNotNull(lock);
        assertEquals(LockModeType.PESSIMISTIC_WRITE, lock.value());
    }

    private static AdminSessionService service(
            SpringDataAdminIdentityRepository identities, SpringDataAdminSessionRepository sessions) {
        AdminIdentityAssertionVerifier verifier =
                (issuer, subject, assertion) -> new AdminIdentityAssertionVerifier.VerifiedAssertion(
                        issuer, subject, AdminIdentityAssertionVerifier.Assurance.LOCAL_DETERMINISTIC);
        return new AdminSessionService(
                identities,
                sessions,
                verifier,
                Clock.fixed(NOW, ZoneOffset.UTC),
                Duration.ofMinutes(30),
                Duration.ofHours(8),
                Duration.ofMinutes(5),
                new SecureRandom());
    }

    private static AdminIdentityEntity identity() {
        return new AdminIdentityEntity(
                UUID.fromString("00000000-0000-4000-8000-000000000007"),
                "https://auth.minduel.local/admin",
                "local-system-administrator",
                "Local System Administrator",
                true,
                NOW,
                Set.of("SYSTEM_ADMINISTRATOR"));
    }
}
