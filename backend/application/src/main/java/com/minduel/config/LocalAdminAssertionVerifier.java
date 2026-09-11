package com.minduel.config;

import com.minduel.administration.security.AdminAuthenticationException;
import com.minduel.administration.security.AdminIdentityAssertionVerifier;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Local-only deterministic assertion adapter. Production can replace it with WebAuthn/SSO. */
final class LocalAdminAssertionVerifier implements AdminIdentityAssertionVerifier {
    private final byte[] key;
    private final String configuredIssuer;

    LocalAdminAssertionVerifier(byte[] key, String configuredIssuer) {
        this.key = key.clone();
        this.configuredIssuer = configuredIssuer;
    }

    @Override
    public VerifiedAssertion verify(String issuer, String subject, String assertion) {
        if (!configuredIssuer.equals(issuer) || subject == null || subject.isBlank() || assertion == null) {
            throw new AdminAuthenticationException("administrator assertion is invalid");
        }
        byte[] expected = sign(issuer + "\n" + subject);
        byte[] supplied;
        try {
            supplied = Base64.getUrlDecoder().decode(assertion);
        } catch (IllegalArgumentException exception) {
            throw new AdminAuthenticationException("administrator assertion is invalid");
        }
        if (!MessageDigest.isEqual(expected, supplied)) {
            throw new AdminAuthenticationException("administrator assertion is invalid");
        }
        return new VerifiedAssertion(issuer, subject, Assurance.LOCAL_DETERMINISTIC);
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 is unavailable", exception);
        }
    }
}
