package com.minduel.common.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.common.security.OutboundDestinationPolicy.Destination;
import com.minduel.common.security.OutboundDestinationPolicy.Purpose;
import java.net.InetAddress;
import java.net.URI;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class OutboundDestinationPolicyTest {
    private static final Destination GOOGLE =
            new Destination(Purpose.IDENTITY, "oauth2.googleapis.com", 443, Set.of("/token", "/tokeninfo"));

    @Test
    void acceptsExactPurposeHostPortPathAndPublicResolution() throws Exception {
        var policy = policy("142.250.74.10");
        assertDoesNotThrow(() -> policy.validate(URI.create("https://oauth2.googleapis.com/token"), Purpose.IDENTITY));
    }

    @Test
    void rejectsSchemeCredentialsFragmentPortHostSuffixAndWrongPurpose() throws Exception {
        var policy = policy("142.250.74.10");
        assertThrows(
                SecurityException.class,
                () -> policy.validate(URI.create("http://oauth2.googleapis.com/token"), Purpose.IDENTITY));
        assertThrows(
                SecurityException.class,
                () -> policy.validate(URI.create("https://user@oauth2.googleapis.com/token"), Purpose.IDENTITY));
        assertThrows(
                SecurityException.class,
                () -> policy.validate(URI.create("https://oauth2.googleapis.com/token#x"), Purpose.IDENTITY));
        assertThrows(
                SecurityException.class,
                () -> policy.validate(URI.create("https://oauth2.googleapis.com:8443/token"), Purpose.IDENTITY));
        assertThrows(
                SecurityException.class,
                () -> policy.validate(
                        URI.create("https://oauth2.googleapis.com.attacker.example/token"), Purpose.IDENTITY));
        assertThrows(
                SecurityException.class,
                () -> policy.validate(URI.create("https://oauth2.googleapis.com/token"), Purpose.FCM));
    }

    @Test
    void rejectsPrivateLinkLocalLoopbackMetadataCarrierGradeAndDnsRebinding() throws Exception {
        for (String address :
                List.of("127.0.0.1", "10.0.0.1", "169.254.169.254", "100.64.0.1", "::1", "fc00::1", "fe80::1")) {
            assertThrows(SecurityException.class, () -> policy(address)
                    .validate(URI.create("https://oauth2.googleapis.com/token"), Purpose.IDENTITY));
        }
        var rebinding = new OutboundDestinationPolicy(
                Set.of(GOOGLE),
                host -> List.of(InetAddress.getByName("142.250.74.10"), InetAddress.getByName("169.254.169.254")));
        assertThrows(
                SecurityException.class,
                () -> rebinding.validate(URI.create("https://oauth2.googleapis.com/token"), Purpose.IDENTITY));
    }

    @Test
    void redirectsMustBeValidatedIndependently() throws Exception {
        var policy = policy("142.250.74.10");
        policy.validate(URI.create("https://oauth2.googleapis.com/token"), Purpose.IDENTITY);
        assertThrows(
                SecurityException.class,
                () -> policy.validate(URI.create("https://169.254.169.254/latest/meta-data"), Purpose.IDENTITY));
    }

    private static OutboundDestinationPolicy policy(String address) throws Exception {
        InetAddress resolved = InetAddress.getByName(address);
        return new OutboundDestinationPolicy(Set.of(GOOGLE), host -> List.of(resolved));
    }
}
