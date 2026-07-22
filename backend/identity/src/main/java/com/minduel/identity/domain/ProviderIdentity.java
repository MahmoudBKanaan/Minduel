package com.minduel.identity.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * External identity-provider binding. Durable identity key is the immutable {@code (issuer,
 * subject)} pair — never email. Email may be stored only as an optional encrypted claim.
 */
public record ProviderIdentity(
        UUID id,
        UUID accountId,
        String issuer,
        String subject,
        Optional<byte[]> emailCiphertext,
        boolean emailVerified,
        Instant createdAt) {
    public ProviderIdentity {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accountId, "accountId");
        issuer = canonicalizeIssuer(issuer);
        subject = requireNonBlank(subject, "subject");
        emailCiphertext =
                Objects.requireNonNull(emailCiphertext, "emailCiphertext").map(ProviderIdentity::copy);
        Objects.requireNonNull(createdAt, "createdAt");
        if (emailCiphertext.isPresent() && emailCiphertext.get().length == 0) {
            throw new IllegalArgumentException("emailCiphertext must not be empty when present");
        }
    }

    public static ProviderIdentity bind(
            UUID id,
            UUID accountId,
            String issuer,
            String subject,
            Optional<byte[]> emailCiphertext,
            boolean emailVerified,
            Instant createdAt) {
        return new ProviderIdentity(
                id, accountId, issuer, subject, emailCiphertext, emailVerified, createdAt);
    }

    /** Stable durable key: issuer + subject (email is never part of the key). */
    public String durableIdentityKey() {
        return issuer + "|" + subject;
    }

    public boolean matches(String candidateIssuer, String candidateSubject) {
        return issuer.equals(canonicalizeIssuer(candidateIssuer))
                && subject.equals(requireNonBlank(candidateSubject, "subject"));
    }

    public boolean hasEncryptedEmailClaim() {
        return emailCiphertext.isPresent();
    }

    /**
     * Returns a copy with an updated encrypted email claim. Does not change issuer/subject (those
     * remain immutable for the binding).
     */
    public ProviderIdentity withEmailClaim(byte[] ciphertext, boolean verified) {
        Objects.requireNonNull(ciphertext, "ciphertext");
        if (ciphertext.length == 0) {
            throw new IllegalArgumentException("ciphertext must not be empty");
        }
        return new ProviderIdentity(
                id, accountId, issuer, subject, Optional.of(copy(ciphertext)), verified, createdAt);
    }

    public ProviderIdentity withoutEmailClaim() {
        return new ProviderIdentity(
                id, accountId, issuer, subject, Optional.empty(), false, createdAt);
    }

    @Override
    public Optional<byte[]> emailCiphertext() {
        return emailCiphertext.map(ProviderIdentity::copy);
    }

    private static String canonicalizeIssuer(String value) {
        String required = requireNonBlank(value, "issuer");
        // Issuers are compared case-sensitively per OIDC, but we trim only.
        return required.trim();
    }

    private static String requireNonBlank(String value, String name) {
        String required = Objects.requireNonNull(value, name).trim();
        if (required.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        if (name.equals("issuer") && required.toLowerCase(Locale.ROOT).startsWith("email:")) {
            throw new IllegalArgumentException("email must not be used as issuer identity key");
        }
        return required;
    }

    private static byte[] copy(byte[] value) {
        return Arrays.copyOf(value, value.length);
    }
}
