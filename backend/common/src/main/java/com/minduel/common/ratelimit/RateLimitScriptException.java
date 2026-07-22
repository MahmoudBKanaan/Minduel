package com.minduel.common.ratelimit;

/** Raised when the rate-limit Redis script cannot be evaluated. */
public final class RateLimitScriptException extends RuntimeException {
    public RateLimitScriptException(String message) {
        super(message);
    }

    public RateLimitScriptException(String message, Throwable cause) {
        super(message, cause);
    }

    public boolean isNoScript() {
        String m = getMessage() == null ? "" : getMessage().toUpperCase();
        return m.contains("NOSCRIPT");
    }
}
