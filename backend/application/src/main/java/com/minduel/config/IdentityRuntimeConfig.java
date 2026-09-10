package com.minduel.config;

import com.minduel.identity.application.ListSessionsUseCase;
import com.minduel.identity.application.TerminateSessionUseCase;
import com.minduel.identity.application.port.IdentityCryptoPort;
import com.minduel.identity.application.port.MagicLinkNotificationPort;
import com.minduel.identity.application.port.ProviderAssertionPort;
import com.minduel.identity.infrastructure.crypto.AesGcmIdentityCrypto;
import com.minduel.identity.infrastructure.provider.CompositeProviderAssertionAdapter;
import com.minduel.identity.infrastructure.provider.LocalProviderAssertionVerifier;
import com.minduel.identity.infrastructure.provider.ProviderAssertionVerifier;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.util.UriComponentsBuilder;

/** Production/local identity adapters backed by configured secrets, PostgreSQL, Redis and mail. */
@Configuration(proxyBeanMethods = false)
class IdentityRuntimeConfig {
    @Bean
    IdentityCryptoPort identityCrypto(RuntimeProperties.Authentication authentication) {
        return new AesGcmIdentityCrypto(
                decodeKey(authentication.identityHmacKey(), "identity-hmac-key"),
                decodeKey(authentication.identityEncryptionKey(), "identity-encryption-key"));
    }

    @Bean
    @ConditionalOnProperty(prefix = "minduel.authentication", name = "local-provider-enabled", havingValue = "true")
    ProviderAssertionVerifier localProviderVerifier(RuntimeProperties.Authentication authentication, Clock clock) {
        return new LocalProviderAssertionVerifier(
                decodeKey(authentication.localProviderKey(), "local-provider-key"), clock);
    }

    @Bean
    ProviderAssertionPort providerAssertionPort(List<ProviderAssertionVerifier> verifiers) {
        return new CompositeProviderAssertionAdapter(verifiers);
    }

    @Bean
    RedisIdentityAdapters redisIdentityAdapters(StringRedisTemplate redis) {
        return new RedisIdentityAdapters(redis);
    }

    @Bean
    @ConditionalOnProperty(prefix = "minduel.authentication", name = "local-provider-enabled", havingValue = "true")
    LocalMagicLinkCapture localMagicLinkCapture(Clock clock, RuntimeProperties.Authentication authentication) {
        return new LocalMagicLinkCapture(clock, authentication.magicLinkTtl());
    }

    @Bean
    MagicLinkNotificationPort magicLinkNotificationPort(
            JavaMailSender mailSender,
            RuntimeProperties.Mail mail,
            RuntimeProperties.Authentication authentication,
            Optional<LocalMagicLinkCapture> localCapture) {
        return (email, language, token, redirectNonce) -> {
            URI link = UriComponentsBuilder.fromUri(authentication.magicLinkBaseUrl())
                    .queryParam("token", token)
                    .queryParam("redirectNonce", redirectNonce)
                    .build()
                    .encode()
                    .toUri();
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mail.from());
            message.setTo(email);
            message.setSubject("ar".equals(language) ? "رابط تسجيل الدخول إلى Minduel" : "Your Minduel sign-in link");
            message.setText(
                    ("ar".equals(language) ? "استخدم الرابط الآتي لتسجيل الدخول:\n" : "Use this link to sign in:\n")
                            + link);
            mailSender.send(message);
            localCapture.ifPresent(capture -> capture.record(email, redirectNonce, token));
        };
    }

    @Bean
    ListSessionsUseCase.CurrentSessionResolver currentSessionResolver(HttpServletRequest request) {
        return actor -> principal(request).map(AuthenticatedPrincipal::sessionId);
    }

    @Bean
    TerminateSessionUseCase.RecentAuthenticationGate recentAuthenticationGate(HttpServletRequest request) {
        return (actor, now, window) -> principal(request)
                .filter(value -> value.accountId().equals(actor.accountId().orElse(null)))
                .map(value -> !value.authenticatedAt().isBefore(now.minus(window)))
                .orElse(false);
    }

    private static Optional<AuthenticatedPrincipal> principal(HttpServletRequest request) {
        Object value = request.getAttribute(AccessTokenAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
        return value instanceof AuthenticatedPrincipal principal ? Optional.of(principal) : Optional.empty();
    }

    static byte[] decodeKey(String encoded, String name) {
        try {
            byte[] key = Base64.getDecoder().decode(encoded.getBytes(StandardCharsets.US_ASCII));
            if (key.length < 32) {
                throw new IllegalArgumentException(name + " must decode to at least 32 bytes");
            }
            return key;
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(name + " must be valid Base64 key material", exception);
        }
    }
}
