package com.minduel.application.api.model;

import jakarta.annotation.Generated;
import java.time.OffsetDateTime;
import java.util.List;

@Generated("minduel-openapi-contract")
public record GetOperationalStatusResponse(
        boolean maintenanceMode,
        List<String> degradedFeatures,
        String minimumProtocolVersion,
        OffsetDateTime serverTime,
        String messageKey) {
    public GetOperationalStatusResponse {
        degradedFeatures = List.copyOf(degradedFeatures);
    }
}
