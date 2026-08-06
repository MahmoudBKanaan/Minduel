package com.minduel.testsupport.fakes;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Fake Firebase Cloud Messaging push adapter (ticket 2170).
 *
 * <p>Records delivery attempts; supports deterministic invalid-token and quota failures.
 */
public final class FakeFcmAdapter extends AbstractFakeAdapter {
    private final List<PushDelivery> deliveries = Collections.synchronizedList(new ArrayList<>());

    public FakeFcmAdapter() {
        super("fake-fcm");
    }

    public String send(String deviceToken, String collapseKey, Map<String, String> data) {
        Objects.requireNonNull(deviceToken, "deviceToken");
        Objects.requireNonNull(data, "data");
        enforceSuccessPath("send");
        if (deviceToken.isBlank() || deviceToken.startsWith("invalid-")) {
            throw new FakeAdapterException(name(), FailureMode.INVALID_ARGUMENT, "invalid device token");
        }
        String messageId = "fcm-fake-" + UUID.nameUUIDFromBytes(deviceToken.getBytes(StandardCharsets.UTF_8));
        deliveries.add(new PushDelivery(messageId, deviceToken, collapseKey, Map.copyOf(data)));
        return messageId;
    }

    public List<PushDelivery> deliveries() {
        synchronized (deliveries) {
            return List.copyOf(deliveries);
        }
    }

    @Override
    protected void clearAdapterState() {
        deliveries.clear();
    }

    public record PushDelivery(String messageId, String deviceToken, String collapseKey, Map<String, String> data) {
        public PushDelivery {
            Objects.requireNonNull(messageId, "messageId");
            Objects.requireNonNull(deviceToken, "deviceToken");
            data = Map.copyOf(Objects.requireNonNull(data, "data"));
        }
    }
}
