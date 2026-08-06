package com.minduel.notification.application;

import java.util.UUID;

public record DeletePushTokenCommand(UUID tokenId) {
    public DeletePushTokenCommand {
        if (tokenId == null) throw new IllegalArgumentException("Token identifier required");
    }
}
