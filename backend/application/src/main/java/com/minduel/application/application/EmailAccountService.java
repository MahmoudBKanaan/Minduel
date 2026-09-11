package com.minduel.application.application;

import com.minduel.application.infrastructure.EmailAccountStore;
import com.minduel.config.LocalEmailCodeCapture;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.minduel.identity.application.ActorContext;
import com.minduel.identity.application.MagicLinkRedeemResult;
import com.minduel.identity.application.RedeemMagicLinkUseCase.AccountResolverByEmail;
import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.IdentityRateLimitPort;
import com.minduel.identity.application.port.SessionCredentialIssuer;
import com.minduel.identity.domain.Account;
import com.minduel.identity.domain.AccountRepository;
import com.minduel.identity.domain.AccountStatus;
import com.minduel.identity.domain.Device;
import com.minduel.identity.domain.DeviceRepository;
import com.minduel.identity.domain.Session;
import com.minduel.identity.domain.SessionRepository;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Email ownership is verified before creating credentials; passwords never enter identity logs. */
@Service
public class EmailAccountService {
    private final EmailAccountStore store;
    private final IdentityCryptoPort crypto;
    private final IdentityRateLimitPort limits;
    private final EmailCodeSender sender;
    private final AccountResolverByEmail resolver;
    private final AccountRepository accounts;
    private final DeviceRepository devices;
    private final SessionRepository sessions;
    private final SessionCredentialIssuer issuer;
    private final Clock clock;
    private final Optional<LocalEmailCodeCapture> localCodes;
    private final SecureRandom random = new SecureRandom();
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);
    private final String dummyHash = passwords.encode(UUID.randomUUID().toString());

    public EmailAccountService(
            EmailAccountStore store,
            IdentityCryptoPort crypto,
            IdentityRateLimitPort limits,
            EmailCodeSender sender,
            AccountResolverByEmail resolver,
            AccountRepository accounts,
            DeviceRepository devices,
            SessionRepository sessions,
            SessionCredentialIssuer issuer,
            Clock clock,
            Optional<LocalEmailCodeCapture> localCodes) {
        this.store = store;
        this.crypto = crypto;
        this.limits = limits;
        this.sender = sender;
        this.resolver = resolver;
        this.accounts = accounts;
        this.devices = devices;
        this.sessions = sessions;
        this.issuer = issuer;
        this.clock = clock;
        this.localCodes = localCodes;
    }

    @Transactional
    public CodeSent sendCode(String email, String purpose, String language, ActorContext actor) {
        String canonical = canonicalEmail(email);
        if (!purpose.equals("REGISTER") && !purpose.equals("RESET")) throw invalidInput();
        byte[] emailHash = crypto.emailLookupHash(canonical);
        store.lockEmail(emailHash);
        Instant now = clock.instant();
        var previous = store.challenge(emailHash, purpose);
        if (previous.isPresent() && previous.get().sentAt().plusSeconds(60).isAfter(now)) {
            long remaining = Duration.between(now, previous.get().sentAt().plusSeconds(60))
                            .toSeconds()
                    + 1;
            var challenge = previous.get();
            return new CodeSent(challenge.id(), (int) remaining,
                    (int) Math.max(0, Duration.between(now, challenge.expiresAt()).toSeconds()),
                    challenge.consumed() || challenge.attempts() >= 5 ? null
                            : localCodes.map(capture -> capture.find(challenge.id())).orElse(null));
        }
        if (!limits.tryAcquireEmailAndIp("code:" + canonical, actor.clientAddress())) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another code");
        }
        UUID id = UUID.randomUUID();
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        store.saveChallenge(id, emailHash, purpose, codeHash(id, code), now, now.plusSeconds(600));
        sender.send(canonical, language, code, purpose);
        localCodes.ifPresent(capture -> capture.record(id, code, now.plusSeconds(600)));
        return new CodeSent(id, 60, 600, localCodes.isPresent() ? code : null);
    }

    @Transactional(noRollbackFor = InvalidCredentials.class)
    public MagicLinkRedeemResult register(Registration input, ActorContext actor) {
        validatePassword(input.password());
        String name = input.name().strip();
        if (name.length() < 2
                || name.length() > 60
                || name.chars().anyMatch(Character::isISOControl)
                || !java.util.Set.of("MALE", "FEMALE", "OTHER").contains(input.sex())
                || !java.util.Set.of("AGE_18_29", "AGE_30_39", "AGE_40_PLUS").contains(input.ageBand()))
            throw invalidInput();
        String email = canonicalEmail(input.email());
        byte[] emailHash = crypto.emailLookupHash(email);
        store.lockEmail(emailHash);
        verifyCode(emailHash, "REGISTER", input.challengeId(), input.code());
        if (store.credential(emailHash).isPresent()) throw new InvalidCredentials();
        Instant now = clock.instant();
        Account account = resolver.findOrCreateForEmailHash(emailHash, now).orElseThrow(InvalidCredentials::new);
        checkAccount(account);
        store.register(
                account.id(),
                emailHash,
                crypto.encryptEmail(email),
                passwords.encode(input.password()),
                crypto.encryptEmail(name),
                input.sex(),
                input.ageBand(),
                now);
        return session(account, input.deviceId(), input.deviceName(), now);
    }

    @Transactional
    public MagicLinkRedeemResult login(
            String email, String password, UUID deviceId, String deviceName, ActorContext actor) {
        String canonical = canonicalEmail(email);
        if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) throw new InvalidCredentials();
        if (!limits.tryAcquireEmailAndIp("password:" + canonical, actor.clientAddress())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before trying again");
        }
        byte[] emailHash = crypto.emailLookupHash(canonical);
        // Serialize login with password reset so an old password cannot create a session after revocation.
        store.lockEmail(emailHash);
        var credential = store.credential(emailHash);
        boolean matches = passwords.matches(
                password,
                credential.map(EmailAccountStore.Credential::passwordHash).orElse(dummyHash));
        if (!matches || credential.isEmpty()) throw new InvalidCredentials();
        Account account = accounts.findById(credential.get().accountId()).orElseThrow(InvalidCredentials::new);
        checkAccount(account);
        return session(account, deviceId, deviceName, clock.instant());
    }

    @Transactional(noRollbackFor = InvalidCredentials.class)
    public MagicLinkRedeemResult reset(Reset input, ActorContext actor) {
        validatePassword(input.password());
        byte[] emailHash = crypto.emailLookupHash(canonicalEmail(input.email()));
        store.lockEmail(emailHash);
        verifyCode(emailHash, "RESET", input.challengeId(), input.code());
        var credential = store.credential(emailHash).orElseThrow(InvalidCredentials::new);
        Account account = accounts.findById(credential.accountId()).orElseThrow(InvalidCredentials::new);
        checkAccount(account);
        Instant now = clock.instant();
        store.changePassword(account.id(), passwords.encode(input.password()), now);
        sessions.revokeAllForAccount(account.id(), now);
        return session(account, input.deviceId(), input.deviceName(), now);
    }

    private void verifyCode(byte[] emailHash, String purpose, UUID challengeId, String code) {
        var challenge = store.challenge(emailHash, purpose).orElseThrow(InvalidCredentials::new);
        if (!challenge.id().equals(challengeId)
                || challenge.consumed()
                || challenge.attempts() >= 5
                || !challenge.expiresAt().isAfter(clock.instant())) throw new InvalidCredentials();
        if (!code.matches("[0-9]{6}") || !MessageDigest.isEqual(challenge.codeHash(), codeHash(challengeId, code))) {
            store.failedAttempt(challenge.id());
            throw new InvalidCredentials();
        }
        store.consume(challenge.id(), clock.instant());
    }

    private byte[] codeHash(UUID id, String code) {
        return crypto.hashToken(id + ":" + code);
    }

    private MagicLinkRedeemResult session(Account account, UUID deviceId, String deviceName, Instant now) {
        Device device = devices.findOwnedDevice(account.id(), deviceId)
                .orElseGet(() -> devices.register(new Device(
                        deviceId, account.id(), deviceName, "ANDROID", "1.0.0", "NORMAL", now, now, Optional.empty())));
        devices.recordSeen(account.id(), device.id(), now, "1.0.0");
        UUID id = UUID.randomUUID();
        var issued = issuer.issue(account.id(), id, now);
        sessions.issue(Session.issue(
                id,
                account.id(),
                device.id(),
                UUID.randomUUID(),
                issued.refreshTokenHash(),
                now,
                now.plus(Duration.ofDays(30))));
        return new MagicLinkRedeemResult(
                account.id(),
                issued.accessToken(),
                issued.accessTokenExpiresAt(),
                issued.refreshToken(),
                id,
                MagicLinkRedeemResult.OnboardingState.REQUIRES_POLICIES);
    }

    private static void checkAccount(Account account) {
        if (account.isDeleted()
                || account.status() == AccountStatus.DELETION_PENDING
                || account.status().isModerationBlock()) {
            throw new InvalidCredentials();
        }
    }

    static String canonicalEmail(String email) {
        String value = email.strip().toLowerCase(Locale.ROOT);
        if (value.length() > 254 || !value.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw invalidInput();
        return value;
    }

    static void validatePassword(String password) {
        // BCrypt has a 72-byte input limit; reject rather than silently truncate.
        boolean hasUppercase = password.chars().anyMatch(character -> character >= 'A' && character <= 'Z');
        boolean hasLowercase = password.chars().anyMatch(character -> character >= 'a' && character <= 'z');
        if (password.length() < 8
                || !hasUppercase
                || !hasLowercase
                || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw invalidInput();
    }

    private static ResponseStatusException invalidInput() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Check the account details");
    }

    public static final class InvalidCredentials extends ResponseStatusException {
        public InvalidCredentials() {
            super(
                    HttpStatus.UNAUTHORIZED,
                    "Unable to complete authentication with the submitted credentials.");
        }
    }

    public interface EmailCodeSender {
        void send(String email, String language, String code, String purpose);
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CodeSent(UUID challengeId, int cooldownSeconds, int expiresInSeconds, String localDevelopmentCode) {
        @Override
        public String toString() {
            return "CodeSent[redacted]";
        }
    }

    public record Registration(
            String email,
            UUID challengeId,
            String code,
            String password,
            String name,
            String sex,
            String ageBand,
            UUID deviceId,
            String deviceName) {
        @Override
        public String toString() {
            return "Registration[redacted]";
        }
    }

    public record Reset(
            String email, UUID challengeId, String code, String password, UUID deviceId, String deviceName) {
        @Override
        public String toString() {
            return "Reset[redacted]";
        }
    }
}
