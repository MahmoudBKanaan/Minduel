package com.minduel.common.security;

import com.minduel.common.security.OutboundDestinationPolicy.Purpose;
import com.minduel.common.security.OutboundDestinationPolicy.ValidatedDestination;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Mandatory outbound HTTP boundary. The transport receives validated addresses and must connect to
 * one of them while preserving the validated TLS hostname. Redirects are never followed implicitly.
 */
public final class AllowListedOutboundHttpClient {
    private static final int MAX_REDIRECTS = 3;
    private final OutboundDestinationPolicy policy;
    private final PinnedTransport transport;

    public AllowListedOutboundHttpClient(OutboundDestinationPolicy policy, PinnedTransport transport) {
        this.policy = Objects.requireNonNull(policy, "policy");
        this.transport = Objects.requireNonNull(transport, "transport");
    }

    public Response send(Request request) {
        Objects.requireNonNull(request, "request");
        Request current = request;
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            ValidatedDestination destination = policy.validate(current.uri(), current.purpose());
            Response response = transport.send(destination, current);
            Optional<URI> redirect = response.redirectLocation();
            if (redirect.isEmpty()) {
                return response;
            }
            if (redirects == MAX_REDIRECTS) {
                throw new SecurityException("Outbound redirect limit exceeded");
            }
            URI target = current.uri().resolve(redirect.orElseThrow());
            policy.validate(target, current.purpose());
            current = new Request("GET", target, current.purpose(), Map.of(), new byte[0], current.timeout());
        }
        throw new SecurityException("Outbound request rejected");
    }

    public record Request(
            String method,
            URI uri,
            Purpose purpose,
            Map<String, String> headers,
            byte[] body,
            Duration timeout) {
        public Request {
            if (!SetHolder.METHODS.contains(method) || timeout == null || timeout.isNegative() || timeout.isZero()) {
                throw new IllegalArgumentException("Invalid outbound request");
            }
            Objects.requireNonNull(uri, "uri");
            Objects.requireNonNull(purpose, "purpose");
            headers = Map.copyOf(Objects.requireNonNull(headers, "headers"));
            body = Objects.requireNonNull(body, "body").clone();
            if (headers.keySet().stream().anyMatch(name -> name.equalsIgnoreCase("host")
                    || name.equalsIgnoreCase("forwarded")
                    || name.toLowerCase(java.util.Locale.ROOT).startsWith("x-forwarded-"))) {
                throw new IllegalArgumentException("Transport-controlled header supplied");
            }
        }

        @Override
        public byte[] body() {
            return body.clone();
        }
    }

    public record Response(int status, Map<String, String> headers, byte[] body) {
        public Response {
            headers = Map.copyOf(headers);
            body = body.clone();
        }

        public Optional<URI> redirectLocation() {
            if (status < 300 || status > 399) {
                return Optional.empty();
            }
            return headers.entrySet().stream()
                    .filter(entry -> entry.getKey().equalsIgnoreCase("location"))
                    .map(Map.Entry::getValue)
                    .findFirst()
                    .map(URI::create);
        }

        @Override
        public byte[] body() {
            return body.clone();
        }
    }

    @FunctionalInterface
    public interface PinnedTransport {
        Response send(ValidatedDestination destination, Request request);
    }

    private static final class SetHolder {
        private static final java.util.Set<String> METHODS = java.util.Set.of("GET", "POST");
    }
}
