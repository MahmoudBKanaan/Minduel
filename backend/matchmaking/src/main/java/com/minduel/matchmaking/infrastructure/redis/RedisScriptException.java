package com.minduel.matchmaking.infrastructure.redis;

/** Raised when a Redis script evaluation fails or returns a mapped error reply. */
public final class RedisScriptException extends RuntimeException {
    private final String replyCode;

    public RedisScriptException(String message) {
        super(message);
        this.replyCode = extractCode(message);
    }

    public RedisScriptException(String message, Throwable cause) {
        super(message, cause);
        this.replyCode = extractCode(message);
    }

    public String replyCode() {
        return replyCode;
    }

    public boolean isNoScript() {
        String m = getMessage() == null ? "" : getMessage().toUpperCase(java.util.Locale.ROOT);
        return m.contains("NOSCRIPT");
    }

    private static String extractCode(String message) {
        if (message == null || message.isBlank()) {
            return "UNKNOWN";
        }
        String trimmed = message.trim();
        int space = trimmed.indexOf(' ');
        String token = space < 0 ? trimmed : trimmed.substring(0, space);
        if (token.startsWith("ERR")) {
            String rest = trimmed.substring(token.length()).trim();
            int next = rest.indexOf(' ');
            return next < 0 ? rest : rest.substring(0, next);
        }
        return token;
    }
}
