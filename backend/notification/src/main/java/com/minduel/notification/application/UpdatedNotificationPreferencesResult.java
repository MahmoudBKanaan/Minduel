package com.minduel.notification.application;

public record UpdatedNotificationPreferencesResult(
        boolean match,
        boolean accountSecurity,
        boolean moderation,
        boolean operations,
        boolean marketing,
        long version) {}
