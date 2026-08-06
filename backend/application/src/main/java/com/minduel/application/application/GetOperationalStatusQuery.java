package com.minduel.application.application;

public record GetOperationalStatusQuery(String clientProtocolVersion) {
    public GetOperationalStatusQuery {
        if (clientProtocolVersion == null || clientProtocolVersion.isBlank() || clientProtocolVersion.length() > 64)
            throw new IllegalArgumentException("Valid client protocol version required");
    }
}
