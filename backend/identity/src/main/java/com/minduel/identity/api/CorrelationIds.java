package com.minduel.identity.api;

import java.security.SecureRandom;
import java.util.UUID;
import java.util.regex.Pattern;

final class CorrelationIds {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern UUID_V7 = Pattern.compile(
            "^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$");

    private CorrelationIds() {}

    static UUID acceptOrGenerate(String candidate) {
        if (candidate != null) {
            if (!UUID_V7.matcher(candidate).matches()) {
                throw new IllegalArgumentException("X-Correlation-Id must be a UUIDv7 value");
            }
            return UUID.fromString(candidate);
        }
        long milliseconds = System.currentTimeMillis() & 0xFFFFFFFFFFFFL;
        long most = (milliseconds << 16) | 0x7000L | RANDOM.nextInt(0x1000);
        long least = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(most, least);
    }
}
