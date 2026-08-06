package com.minduel.notification.api.model;

import jakarta.annotation.Generated;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record DeletePushTokenRequest(@NotNull UUID tokenId) {}
