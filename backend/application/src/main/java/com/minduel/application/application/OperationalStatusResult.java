package com.minduel.application.application;

import java.time.OffsetDateTime;
import java.util.List;

public record OperationalStatusResult(
        boolean maintenanceMode,
        List<String> degradedFeatures,
        String minimumProtocolVersion,
        OffsetDateTime serverTime,
        String messageKey) {
    public OperationalStatusResult {
        degradedFeatures = List.copyOf(degradedFeatures);
    }
}
