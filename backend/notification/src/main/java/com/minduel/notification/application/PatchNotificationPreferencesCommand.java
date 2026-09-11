package com.minduel.notification.application;

public record PatchNotificationPreferencesCommand(
        boolean match,
        boolean accountSecurity,
        boolean moderation,
        boolean operations,
        boolean marketing,
        long expectedVersion,
        String idempotencyKey) {
    public PatchNotificationPreferencesCommand {
        if (expectedVersion < 0) throw new IllegalArgumentException("Expected version must be nonnegative");
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9._:-]{16,128}$")) {
            throw new IllegalArgumentException("Valid idempotency key required");
        }
    }
}
