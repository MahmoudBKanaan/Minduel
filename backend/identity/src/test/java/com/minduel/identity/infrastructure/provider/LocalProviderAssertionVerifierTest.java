package com.minduel.identity.infrastructure.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class LocalProviderAssertionVerifierTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-06T18:00:00Z"), ZoneOffset.UTC);
    private final LocalProviderAssertionVerifier verifier = new LocalProviderAssertionVerifier(
            "local-provider-key-material-32byte".getBytes(StandardCharsets.UTF_8), CLOCK);

    @Test
    void issuesAndVerifiesNonceBoundLocalAssertions() {
        String assertion = verifier.issue("local-participant-1", "nonce-123");
        var verified = verifier.verify(assertion, "nonce-123");
        assertThat(verified.issuer()).isEqualTo(LocalProviderAssertionVerifier.ISSUER);
        assertThat(verified.subject()).isEqualTo("local-participant-1");
    }

    @Test
    void rejectsTamperingAndWrongNonce() {
        String assertion = verifier.issue("local-participant-1", "nonce-123");
        assertThatThrownBy(() -> verifier.verify(assertion + "x", "nonce-123"))
                .isInstanceOf(ProviderVerificationException.class);
        assertThatThrownBy(() -> verifier.verify(assertion, "other-nonce"))
                .isInstanceOf(ProviderVerificationException.class);
    }
}
