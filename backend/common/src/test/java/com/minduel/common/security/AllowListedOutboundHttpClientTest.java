package com.minduel.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.minduel.common.security.AllowListedOutboundHttpClient.Request;
import com.minduel.common.security.AllowListedOutboundHttpClient.Response;
import com.minduel.common.security.OutboundDestinationPolicy.Destination;
import com.minduel.common.security.OutboundDestinationPolicy.Purpose;
import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class AllowListedOutboundHttpClientTest {
    @Test
    void suppliesPinnedValidatedAddressesToTransport() throws Exception {
        var policy = policy();
        var client = new AllowListedOutboundHttpClient(policy, (destination, request) -> {
            assertEquals("142.250.74.10", destination.addresses().getFirst().getHostAddress());
            return new Response(200, Map.of(), new byte[0]);
        });
        assertEquals(
                200, client.send(request("https://oauth2.googleapis.com/token")).status());
    }

    @Test
    void rejectsRedirectToUnapprovedOrPrivateDestinationBeforeSecondConnection() throws Exception {
        var client = new AllowListedOutboundHttpClient(
                policy(),
                (destination, request) ->
                        new Response(302, Map.of("Location", "https://169.254.169.254/latest/meta-data"), new byte[0]));
        assertThrows(SecurityException.class, () -> client.send(request("https://oauth2.googleapis.com/token")));
    }

    @Test
    void rejectsCallerControlledRoutingHeaders() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new Request(
                        "POST",
                        URI.create("https://oauth2.googleapis.com/token"),
                        Purpose.IDENTITY,
                        Map.of("Host", "attacker.example"),
                        new byte[0],
                        Duration.ofSeconds(5)));
    }

    private static Request request(String uri) {
        return new Request("POST", URI.create(uri), Purpose.IDENTITY, Map.of(), new byte[0], Duration.ofSeconds(5));
    }

    private static OutboundDestinationPolicy policy() throws Exception {
        var destination = new Destination(Purpose.IDENTITY, "oauth2.googleapis.com", 443, Set.of("/token"));
        var address = InetAddress.getByName("142.250.74.10");
        return new OutboundDestinationPolicy(Set.of(destination), host -> List.of(address));
    }
}
