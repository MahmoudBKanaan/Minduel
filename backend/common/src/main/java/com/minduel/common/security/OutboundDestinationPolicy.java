package com.minduel.common.security;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Fail-closed SSRF policy for every server-side HTTP request. Callers must validate the initial
 * URI and every redirect target immediately before connecting. The HTTP transport must pin the
 * validated address for the connection so a second DNS lookup cannot introduce rebinding.
 */
public final class OutboundDestinationPolicy {
    private final Set<Destination> destinations;
    private final AddressResolver resolver;

    public OutboundDestinationPolicy(Set<Destination> destinations, AddressResolver resolver) {
        this.destinations = Set.copyOf(Objects.requireNonNull(destinations, "destinations"));
        this.resolver = Objects.requireNonNull(resolver, "resolver");
        if (this.destinations.isEmpty()) {
            throw new IllegalArgumentException("At least one outbound destination is required");
        }
    }

    public ValidatedDestination validate(URI uri, Purpose purpose) {
        Objects.requireNonNull(uri, "uri");
        Objects.requireNonNull(purpose, "purpose");
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || uri.getRawUserInfo() != null
                || uri.getRawFragment() != null
                || !uri.isAbsolute()) {
            throw rejected();
        }

        String host = canonicalHost(uri.getHost());
        int port = uri.getPort() == -1 ? 443 : uri.getPort();
        String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
        Destination match = destinations.stream()
                .filter(candidate -> candidate.purpose() == purpose
                        && candidate.host().equals(host)
                        && candidate.port() == port
                        && candidate.allowsPath(path))
                .findFirst()
                .orElseThrow(OutboundDestinationPolicy::rejected);

        List<InetAddress> addresses;
        try {
            addresses = List.copyOf(resolver.resolve(host));
        } catch (UnknownHostException exception) {
            throw rejected();
        }
        if (addresses.isEmpty() || addresses.stream().anyMatch(OutboundDestinationPolicy::isNonPublic)) {
            throw rejected();
        }
        return new ValidatedDestination(uri, match, addresses);
    }

    private static String canonicalHost(String host) {
        String value = host.toLowerCase(Locale.ROOT);
        return value.endsWith(".") ? value.substring(0, value.length() - 1) : value;
    }

    static boolean isNonPublic(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        if (bytes.length == 4) {
            int first = Byte.toUnsignedInt(bytes[0]);
            int second = Byte.toUnsignedInt(bytes[1]);
            return first == 0
                    || first == 127
                    || first >= 224
                    || (first == 100 && second >= 64 && second <= 127)
                    || (first == 192 && second == 0)
                    || (first == 198 && (second == 18 || second == 19));
        }
        int first = Byte.toUnsignedInt(bytes[0]);
        return (first & 0xfe) == 0xfc;
    }

    private static SecurityException rejected() {
        return new SecurityException("Outbound destination rejected by policy");
    }

    public enum Purpose {
        IDENTITY,
        FCM,
        APPROVED_PROCESSOR
    }

    public record Destination(Purpose purpose, String host, int port, Set<String> pathPrefixes) {
        public Destination {
            Objects.requireNonNull(purpose, "purpose");
            host = canonicalHost(Objects.requireNonNull(host, "host"));
            pathPrefixes = Set.copyOf(Objects.requireNonNull(pathPrefixes, "pathPrefixes"));
            if (host.isBlank()
                    || host.contains(":")
                    || port < 1
                    || port > 65535
                    || pathPrefixes.isEmpty()
                    || pathPrefixes.stream().anyMatch(path -> !path.startsWith("/"))) {
                throw new IllegalArgumentException("Invalid outbound destination");
            }
        }

        boolean allowsPath(String path) {
            return pathPrefixes.stream()
                    .anyMatch(prefix ->
                            path.equals(prefix) || path.startsWith(prefix.endsWith("/") ? prefix : prefix + "/"));
        }
    }

    public record ValidatedDestination(URI uri, Destination destination, List<InetAddress> addresses) {
        public ValidatedDestination {
            addresses = List.copyOf(addresses);
        }
    }

    @FunctionalInterface
    public interface AddressResolver {
        List<InetAddress> resolve(String host) throws UnknownHostException;

        static AddressResolver system() {
            return host -> List.of(InetAddress.getAllByName(host));
        }
    }
}
