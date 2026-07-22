package com.minduel.identity.application;

public record MagicLinkRequestResult(boolean accepted, int cooldownSeconds) {
    public MagicLinkRequestResult {
        if (cooldownSeconds < 0) throw new IllegalArgumentException("cooldownSeconds must not be negative");
    }
}
