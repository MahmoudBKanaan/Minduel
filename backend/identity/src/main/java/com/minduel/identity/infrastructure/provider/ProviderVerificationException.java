package com.minduel.identity.infrastructure.provider;

/** Raised when a provider assertion fails cryptographic or policy validation. */
public final class ProviderVerificationException extends RuntimeException {
    public ProviderVerificationException(String message) {
        super(message);
    }

    public ProviderVerificationException(String message, Throwable cause) {
        super(message, cause);
    }
}
