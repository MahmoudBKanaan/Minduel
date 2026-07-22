package com.minduel.identity.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.IdentityRateLimitPort;
import com.minduel.identity.application.port.MagicLinkNotificationPort;
import com.minduel.identity.domain.MagicLink;
import com.minduel.identity.domain.MagicLinkRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RequestMagicLinkUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-07-19T16:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryMagicLinks links;
    private AtomicInteger notifications;
    private AtomicInteger rateLimitChecks;
    private RequestMagicLinkUseCase useCase;
    private boolean rateLimitAllow = true;

    @BeforeEach
    void setUp() {
        links = new InMemoryMagicLinks();
        notifications = new AtomicInteger();
        rateLimitChecks = new AtomicInteger();
        IdentityCryptoPort crypto = new IdentityCryptoPort() {
            @Override
            public byte[] emailLookupHash(String canonicalEmail) {
                return sha(canonicalEmail);
            }

            @Override
            public byte[] encryptEmail(String canonicalEmail) {
                return ("enc:" + canonicalEmail).getBytes(StandardCharsets.UTF_8);
            }

            @Override
            public byte[] hashToken(String rawToken) {
                return sha(rawToken);
            }

            @Override
            public String generateOpaqueToken() {
                return "opaque-token-value-123456";
            }
        };
        IdentityRateLimitPort rates = (email, ip) -> {
            rateLimitChecks.incrementAndGet();
            return rateLimitAllow;
        };
        MagicLinkNotificationPort notify = (email, language, token, nonce) -> notifications.incrementAndGet();
        useCase = new RequestMagicLinkUseCase(links, crypto, rates, notify, CLOCK);
    }

    @Test
    void canonicalisesDomainAppliesRateLimitStoresHashAndNotifies() {
        MagicLinkRequestResult result = useCase.request(
                new MagicLinkRequestCommand(
                        "User@Example.COM",
                        MagicLinkRequestCommand.Language.en,
                        "redirect-nonce",
                        "idempotency-key-20"),
                new ActorContext(java.util.UUID.randomUUID(), Optional.empty(), "10.0.0.1"));

        assertTrue(result.accepted());
        assertEquals(RequestMagicLinkUseCase.DEFAULT_COOLDOWN_SECONDS, result.cooldownSeconds());
        assertEquals(1, rateLimitChecks.get());
        assertEquals(1, links.issued.size());
        assertEquals(1, notifications.get());
        assertEquals("en", links.issued.getFirst().language());
        // Token hash stored, not raw token
        assertTrue(links.issued.getFirst().tokenHash().length > 0);
    }

    @Test
    void antiEnumerationWhenRateLimitedOrCooldowning() {
        rateLimitAllow = false;
        MagicLinkRequestResult limited = useCase.request(
                new MagicLinkRequestCommand(
                        "a@b.co",
                        MagicLinkRequestCommand.Language.ar,
                        "nonce",
                        "idempotency-key-21"),
                new ActorContext(java.util.UUID.randomUUID(), Optional.empty(), "1.1.1.1"));
        assertTrue(limited.accepted());
        assertEquals(0, links.issued.size());
        assertEquals(0, notifications.get());

        rateLimitAllow = true;
        useCase.request(
                new MagicLinkRequestCommand(
                        "a@b.co", MagicLinkRequestCommand.Language.en, "n", "idempotency-key-22"),
                new ActorContext(java.util.UUID.randomUUID(), Optional.empty(), "1.1.1.1"));
        MagicLinkRequestResult cooldown = useCase.request(
                new MagicLinkRequestCommand(
                        "a@b.co", MagicLinkRequestCommand.Language.en, "n", "idempotency-key-23"),
                new ActorContext(java.util.UUID.randomUUID(), Optional.empty(), "1.1.1.1"));
        assertTrue(cooldown.accepted());
        assertEquals(1, links.issued.size()); // second request did not issue another
        assertEquals(1, notifications.get());
    }

    @Test
    void canonicalizeEmailLowercasesDomain() {
        assertEquals("user@example.com", RequestMagicLinkUseCase.canonicalizeEmail("User@Example.COM"));
    }

    private static byte[] sha(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    static final class InMemoryMagicLinks implements MagicLinkRepository {
        final List<MagicLink> issued = new ArrayList<>();

        @Override
        public MagicLink issue(MagicLink magicLink) {
            issued.add(magicLink);
            return magicLink;
        }

        @Override
        public Optional<MagicLink> findRedeemableByTokenHash(byte[] tokenHash, Instant now) {
            return Optional.empty();
        }

        @Override
        public Optional<MagicLink> findLatestActiveByEmailHash(byte[] emailLookupHash, Instant now) {
            return issued.stream()
                    .filter(l -> java.util.Arrays.equals(l.emailLookupHash(), emailLookupHash))
                    .filter(l -> l.redeemedAt().isEmpty() && l.expiresAt().isAfter(now))
                    .findFirst();
        }

        @Override
        public boolean redeem(byte[] tokenHash, Instant redeemedAt) {
            return false;
        }
    }
}
