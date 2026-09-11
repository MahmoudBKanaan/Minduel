package com.minduel.notification.api.model;

import jakarta.annotation.Generated;
import java.util.UUID;

@Generated("minduel-openapi-contract")
public record RegisterPushTokenResponse(boolean registered, UUID tokenId) {}
