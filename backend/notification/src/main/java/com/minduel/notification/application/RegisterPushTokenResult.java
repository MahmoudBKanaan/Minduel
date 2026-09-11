package com.minduel.notification.application;

import java.util.UUID;

public record RegisterPushTokenResult(boolean registered, UUID tokenId) {}
