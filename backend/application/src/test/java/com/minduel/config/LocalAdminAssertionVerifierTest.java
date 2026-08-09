package com.minduel.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.administration.security.AdminAuthenticationException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class LocalAdminAssertionVerifierTest {
    private static final String ISSUER = "https://auth.minduel.local/admin";
    private static final String SUBJECT = "local-system-administrator";
    private static final byte[] KEY = "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.US_ASCII);

    @Test
    void acceptsDeterministicLocalAssertionAndBindsIssuerSubject() throws Exception {
        var verifier = new LocalAdminAssertionVerifier(KEY, ISSUER);
        String assertion = assertion(ISSUER, SUBJECT);

        var verified = verifier.verify(ISSUER, SUBJECT, assertion);

        assertEquals(SUBJECT, verified.subject());
        assertThrows(AdminAuthenticationException.class, () -> verifier.verify(ISSUER, "different", assertion));
        assertThrows(
                AdminAuthenticationException.class,
                () -> verifier.verify("https://participant.invalid", SUBJECT, assertion));
    }

    private static String assertion(String issuer, String subject) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(KEY, "HmacSHA256"));
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(mac.doFinal((issuer + "\n" + subject).getBytes(StandardCharsets.UTF_8)));
    }
}
