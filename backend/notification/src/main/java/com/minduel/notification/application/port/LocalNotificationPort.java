package com.minduel.notification.application.port;

import java.util.UUID;

/** Local acceptance delivery boundary that records a notification without an external push vendor. */
public interface LocalNotificationPort {
    DeliveryReceipt deliver(UUID accountId, UUID eventId, String templateKey, String language);

    record DeliveryReceipt(UUID deliveryId, String providerMessageId) {}
}
