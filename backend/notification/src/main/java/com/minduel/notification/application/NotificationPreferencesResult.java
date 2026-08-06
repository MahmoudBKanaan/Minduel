package com.minduel.notification.application;

public record NotificationPreferencesResult(
        boolean match,
        boolean accountSecurity,
        boolean moderation,
        boolean operations,
        boolean marketing,
        long version) {}
