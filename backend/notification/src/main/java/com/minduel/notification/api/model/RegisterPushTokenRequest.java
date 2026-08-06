package com.minduel.notification.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record RegisterPushTokenRequest(
        @NotNull UUID deviceId,
        @NotNull Provider provider,
        @NotBlank @Size(max = 4096) String token,
        @NotBlank @Size(max = 64) String appVersion) {
    public enum Provider {
        FCM
    }
}
