package com.minduel.identity.application;

public final class AuthenticationFailureException extends RuntimeException {
    public AuthenticationFailureException() {
        super("Provider authentication failed");
    }
}
