package com.minduel.identity.application;

import java.util.Locale;
import java.util.Objects;

public record MagicLinkRequestCommand(String email, Language language, String redirectNonce, String idempotencyKey) {
    public MagicLinkRequestCommand {
        Objects.requireNonNull(language);
        email = bounded(email, 254, "email").toLowerCase(Locale.ROOT);
        if (email.length() < 3 || !email.contains("@")) throw new IllegalArgumentException("email is invalid");
        redirectNonce = bounded(redirectNonce, 256, "redirectNonce");
        idempotencyKey = bounded(idempotencyKey, 128, "idempotencyKey");
        if (idempotencyKey.length() < 16) throw new IllegalArgumentException("idempotencyKey is too short");
    }

    private static String bounded(String value, int maximum, String name) {
        if (value == null || value.isBlank() || value.length() > maximum) {
            throw new IllegalArgumentException(name + " is invalid");
        }
        return value.strip();
    }

    public enum Language {
        en,
        ar
    }
}
