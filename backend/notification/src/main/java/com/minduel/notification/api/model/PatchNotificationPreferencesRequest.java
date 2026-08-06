package com.minduel.notification.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Generated("minduel-openapi-contract")
public record PatchNotificationPreferencesRequest(
        @NotNull Boolean match,
        @NotNull Boolean accountSecurity,
        @NotNull Boolean moderation,
        @NotNull Boolean operations,
        @NotNull Boolean marketing,
        @Min(0) long expectedVersion) {}
