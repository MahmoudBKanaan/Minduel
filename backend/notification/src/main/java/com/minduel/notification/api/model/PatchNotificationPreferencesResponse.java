package com.minduel.notification.api.model;

import jakarta.annotation.Generated;

@Generated("minduel-openapi-contract")
public record PatchNotificationPreferencesResponse(
        boolean match,
        boolean accountSecurity,
        boolean moderation,
        boolean operations,
        boolean marketing,
        long version) {}
