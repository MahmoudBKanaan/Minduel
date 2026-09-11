package com.minduel.privacy.application;

public record RequestExportCommand(Format format, String recentAuthenticationToken, String idempotencyKey) {
    public RequestExportCommand {
        if (format != Format.JSON_ZIP
                || recentAuthenticationToken == null
                || recentAuthenticationToken.isBlank()
                || recentAuthenticationToken.length() > 4096) {
            throw new IllegalArgumentException("Valid format and recent authentication proof required");
        }
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9._:-]{16,128}$")) {
            throw new IllegalArgumentException("Valid idempotency key required");
        }
    }

    public enum Format {
        JSON_ZIP
    }
}
