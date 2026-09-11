package com.minduel.application.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.minduel.application.infrastructure.EmailAccountStore;
import com.minduel.config.LocalEmailCodeCapture;
import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.RedeemMagicLinkUseCase.AccountResolverByEmail;
import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.IdentityRateLimitPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.SessionRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class EmailAccountServiceTest {
    private final Instant now = Instant.parse("2026-09-10T12:00:00Z");
    private final byte[] emailHash = new byte[32];
    private final UUID challengeId = UUID.randomUUID();
    private final UUID deviceId = UUID.randomUUID();
    private final Account account = Account.active(UUID.randomUUID(), now);
    private final EmailAccountStore store = mock(EmailAccountStore.class);
    private final IdentityCryptoPort crypto = mock(IdentityCryptoPort.class);
    private final IdentityRateLimitPort limits = mock(IdentityRateLimitPort.class);
    private final EmailAccountService.EmailCodeSender sender = mock(EmailAccountService.EmailCodeSender.class);
    private final AccountResolverByEmail resolver = mock(AccountResolverByEmail.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final DeviceRepository devices = mock(DeviceRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final SessionCredentialIssuer issuer = mock(SessionCredentialIssuer.class);
    private final ActorContext actor = new ActorContext(UUID.randomUUID(), Optional.empty(), "127.0.0.1");
    private EmailAccountService service;

    @BeforeEach
    void setup() {
        when(crypto.emailLookupHash(anyString())).thenReturn(emailHash);
        when(crypto.hashToken(anyString()))
                .thenAnswer(i -> i.<String>getArgument(0).getBytes(StandardCharsets.UTF_8));
        when(crypto.encryptEmail(anyString())).thenReturn(new byte[] {8, 9});
        when(limits.tryAcquireEmailAndIp(anyString(), anyString())).thenReturn(true);
        when(resolver.findOrCreateForEmailHash(any(), any())).thenReturn(Optional.of(account));
        when(accounts.findById(account.id())).thenReturn(Optional.of(account));
        when(devices.register(any())).thenAnswer(i -> i.getArgument(0));
        when(issuer.issue(any(), any(), any()))
                .thenReturn(new SessionCredentialIssuer.IssuedCredentials(
                        "access", now.plusSeconds(300), "refresh", new byte[32]));
        service = serviceWithCapture(Optional.empty());
    }

    private EmailAccountService serviceWithCapture(Optional<LocalEmailCodeCapture> capture) {
        return new EmailAccountService(
                store,
                crypto,
                limits,
                sender,
                resolver,
                accounts,
                devices,
                sessions,
                issuer,
                Clock.fixed(now, ZoneOffset.UTC), capture);
    }

    private void challenge(Instant expiry, int attempts, boolean consumed) {
        when(store.challenge(emailHash, "REGISTER"))
                .thenReturn(Optional.of(new EmailAccountStore.Challenge(
                        challengeId,
                        (challengeId + ":012345").getBytes(StandardCharsets.UTF_8),
                        expiry,
                        now.minusSeconds(90),
                        attempts,
                        consumed)));
    }

    private EmailAccountService.Registration registration(String code) {
        return new EmailAccountService.Registration(
                "Person@example.com",
                challengeId,
                code,
                "Correct horse battery",
                "Test Person",
                "OTHER",
                "AGE_18_29",
                deviceId,
                "Test phone");
    }

    @Test
    void registrationRequiresCodeAndStoresOnlyPasswordHash() {
        challenge(now.plusSeconds(60), 0, false);
        assertEquals(
                account.id(), service.register(registration("012345"), actor).accountId());
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(store)
                .register(
                        eq(account.id()),
                        eq(emailHash),
                        any(),
                        hash.capture(),
                        any(),
                        eq("OTHER"),
                        eq("AGE_18_29"),
                        eq(now));
        assertNotEquals("Correct horse battery", hash.getValue());
        assertTrue(new BCryptPasswordEncoder().matches("Correct horse battery", hash.getValue()));
        verify(store).consume(challengeId, now);
        verify(sessions).issue(any());
    }

    @Test
    void wrongCodeConsumesAnAttemptWithoutCreatingAnAccount() {
        challenge(now.plusSeconds(60), 0, false);
        assertThrows(
                EmailAccountService.InvalidCredentials.class, () -> service.register(registration("999999"), actor));
        verify(store).failedAttempt(challengeId);
        verifyNoInteractions(resolver);
        verify(store, never()).consume(any(), any());
    }

    @Test
    void expiredConsumedAndLockedCodesCannotBeReused() {
        for (int condition = 0; condition < 3; condition++) {
            challenge(condition == 0 ? now : now.plusSeconds(60), condition == 1 ? 5 : 0, condition == 2);
            assertThrows(
                    EmailAccountService.InvalidCredentials.class,
                    () -> service.register(registration("012345"), actor));
        }
        verifyNoInteractions(resolver, sessions);
    }

    @Test
    void resetCannotUseRegistrationCode() {
        challenge(now.plusSeconds(60), 0, false);
        assertThrows(
                EmailAccountService.InvalidCredentials.class,
                () -> service.reset(
                        new EmailAccountService.Reset(
                                "person@example.com",
                                challengeId,
                                "012345",
                                "New correct horse battery",
                                deviceId,
                                "Test phone"),
                        actor));
        verify(sessions, never()).revokeAllForAccount(any(), any());
    }

    @Test
    void resetChangesHashAndRevokesPreviousSessions() {
        when(store.challenge(emailHash, "RESET"))
                .thenReturn(Optional.of(new EmailAccountStore.Challenge(
                        challengeId,
                        (challengeId + ":012345").getBytes(StandardCharsets.UTF_8),
                        now.plusSeconds(60),
                        now,
                        0,
                        false)));
        when(store.credential(emailHash))
                .thenReturn(Optional.of(new EmailAccountStore.Credential(account.id(), "old hash")));
        service.reset(
                new EmailAccountService.Reset(
                        "person@example.com",
                        challengeId,
                        "012345",
                        "New correct horse battery",
                        deviceId,
                        "Test phone"),
                actor);
        verify(store).changePassword(eq(account.id()), startsWith("$2"), eq(now));
        verify(sessions).revokeAllForAccount(account.id(), now);
        verify(sessions).issue(any());
    }

    @Test
    void resendDuringCooldownDoesNotSendOrInvalidateCode() {
        when(store.challenge(emailHash, "REGISTER"))
                .thenReturn(Optional.of(new EmailAccountStore.Challenge(
                        challengeId, new byte[32], now.plusSeconds(570), now.minusSeconds(30), 0, false)));
        assertEquals(
                challengeId,
                service.sendCode("person@example.com", "REGISTER", "en", actor).challengeId());
        verifyNoInteractions(sender);
        verify(store, never()).saveChallenge(any(), any(), any(), any(), any(), any());
    }

    @Test
    void passwordByteLimitRejectsUnicodeTruncation() {
        assertThrows(ResponseStatusException.class, () -> EmailAccountService.validatePassword("Aa" + "س".repeat(36)));
    }

    @Test
    void newPasswordRequiresEightCharactersUppercaseAndLowercase() {
        EmailAccountService.validatePassword("Abcdefgh");
        assertThrows(ResponseStatusException.class, () -> EmailAccountService.validatePassword("Abcdefg"));
        assertThrows(ResponseStatusException.class, () -> EmailAccountService.validatePassword("abcdefgh"));
        assertThrows(ResponseStatusException.class, () -> EmailAccountService.validatePassword("ABCDEFGH"));
    }
    @Test
    void localAutofillMatchesDeliveredCodeAndCooldownChallenge() {
        var capture = new LocalEmailCodeCapture(Clock.fixed(now, ZoneOffset.UTC));
        var local = serviceWithCapture(Optional.of(capture));
        var result = local.sendCode("person@example.com", "REGISTER", "en", actor);
        assertTrue(result.localDevelopmentCode().matches("[0-9]{6}"));
        verify(sender).send("person@example.com", "en", result.localDevelopmentCode(), "REGISTER");
        assertEquals(result.localDevelopmentCode(), capture.find(result.challengeId()));
        when(store.challenge(emailHash, "REGISTER")).thenReturn(Optional.of(new EmailAccountStore.Challenge(
                result.challengeId(), new byte[32], now.plusSeconds(600), now, 0, false)));
        assertEquals(result.localDevelopmentCode(), local.sendCode("person@example.com", "REGISTER", "en", actor).localDevelopmentCode());
    }

    @Test
    void productionResponseDoesNotExposeCode() {
        var result = service.sendCode("person@example.com", "REGISTER", "en", actor);
        org.junit.jupiter.api.Assertions.assertNull(result.localDevelopmentCode());
    }

    @Test
    void failedDeliveryCannotProduceAutofillResponse() {
        var capture = new LocalEmailCodeCapture(Clock.fixed(now, ZoneOffset.UTC));
        var local = serviceWithCapture(Optional.of(capture));
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("Unavailable"))
                .when(sender).send(anyString(), anyString(), anyString(), anyString());
        assertThrows(org.springframework.mail.MailSendException.class,
                () -> local.sendCode("person@example.com", "REGISTER", "en", actor));
        var id = ArgumentCaptor.forClass(UUID.class);
        verify(store).saveChallenge(id.capture(), any(), any(), any(), any(), any());
        org.junit.jupiter.api.Assertions.assertNull(capture.find(id.getValue()));
    }
}
