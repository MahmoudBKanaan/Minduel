package com.minduel.testsupport.fakes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Fake transactional email sender for magic links and notices (ticket 2170).
 *
 * <p>Captures outbound messages for assertions; never contacts an SMTP/API provider.
 */
public final class FakeEmailAdapter extends AbstractFakeAdapter {
    private final List<OutboundMessage> sent = Collections.synchronizedList(new ArrayList<>());

    public FakeEmailAdapter() {
        super("fake-email");
    }

    public void send(String toEmail, String language, String subject, String body) {
        Objects.requireNonNull(toEmail, "toEmail");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(body, "body");
        enforceSuccessPath("send");
        String normalized = toEmail.trim().toLowerCase(Locale.ROOT);
        if (!normalized.contains("@") || normalized.endsWith("@minduel.prod")) {
            throw new FakeAdapterException(name(), FailureMode.INVALID_ARGUMENT, "rejected address");
        }
        OutboundMessage message = new OutboundMessage(normalized, language, subject, body, Instant.EPOCH);
        sent.add(message);
    }

    /** Magic-link helper matching {@code MagicLinkNotificationPort} shape. */
    public void sendMagicLink(String email, String language, String oneTimeToken, String redirectNonce) {
        send(email, language, "Minduel sign-in", "token=" + oneTimeToken + ";nonce=" + redirectNonce);
    }

    public List<OutboundMessage> sentMessages() {
        synchronized (sent) {
            return List.copyOf(sent);
        }
    }

    @Override
    protected void clearAdapterState() {
        sent.clear();
    }

    public record OutboundMessage(String to, String language, String subject, String body, Instant sentAt) {
        public OutboundMessage {
            Objects.requireNonNull(to, "to");
            Objects.requireNonNull(language, "language");
            Objects.requireNonNull(subject, "subject");
            Objects.requireNonNull(body, "body");
            Objects.requireNonNull(sentAt, "sentAt");
        }
    }
}
