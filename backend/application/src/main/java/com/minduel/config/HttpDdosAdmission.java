package com.minduel.config;

import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded application admission guard complementing Cloud Armor. Edge IP enforcement is primary;
 * this guard prevents bypass/misconfiguration and adds authenticated-account quotas.
 */
final class HttpDdosAdmission {
    static final Set<String> ALLOWED_METHODS = Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    static final int IP_LIMIT = 300;
    static final int ACCOUNT_LIMIT = 180;
    static final int BOT_LIMIT = 60;
    static final int WINDOW_SECONDS = 60;
    static final int MAX_QUOTA_KEYS = 100_000;

    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    HttpDdosAdmission() {
        this(Clock.systemUTC());
    }

    HttpDdosAdmission(Clock clock) {
        this.clock = clock;
    }

    Decision evaluate(HttpServletRequest request) {
        String method = request.getMethod();
        if (method == null || !ALLOWED_METHODS.contains(method.toUpperCase(Locale.ROOT))) {
            return Decision.reject(405, "Method Not Allowed");
        }
        String path = request.getRequestURI();
        if (!isAllowedPath(path)) {
            return Decision.reject(404, "Not Found");
        }
        if (isAmbiguousPath(path)) {
            return Decision.reject(400, "Bad Request");
        }

        String address = boundedIdentity(request.getRemoteAddr(), "unknown");
        if (!acquire("ip:" + address, IP_LIMIT)) {
            return Decision.rateLimited();
        }
        if (isSuspectedBot(request.getHeader("User-Agent")) && !acquire("bot:" + address, BOT_LIMIT)) {
            return Decision.rateLimited();
        }
        Principal principal = request.getUserPrincipal();
        if (principal != null
                && principal.getName() != null
                && !acquire("account:" + boundedIdentity(principal.getName(), "unknown"), ACCOUNT_LIMIT)) {
            return Decision.rateLimited();
        }
        return Decision.allow();
    }

    int retainedQuotaKeys() {
        return windows.size();
    }

    private boolean acquire(String key, int limit) {
        Instant now = clock.instant();
        Window existing = windows.get(key);
        if (existing == null && windows.size() >= MAX_QUOTA_KEYS) {
            prune(now);
            if (windows.size() >= MAX_QUOTA_KEYS) {
                return false;
            }
        }
        Window window = windows.compute(key, (ignored, current) -> {
            if (current == null || !current.expiresAt().isAfter(now)) {
                return new Window(new AtomicInteger(1), now.plusSeconds(WINDOW_SECONDS));
            }
            current.count().incrementAndGet();
            return current;
        });
        return window.count().get() <= limit;
    }

    private void prune(Instant now) {
        windows.entrySet().removeIf(entry -> !entry.getValue().expiresAt().isAfter(now));
    }

    static boolean isAllowedPath(String path) {
        return path != null
                && (path.equals("/v1")
                        || path.startsWith("/v1/")
                        || path.equals("/admin")
                        || path.startsWith("/admin/")
                        || path.equals("/ws")
                        || path.startsWith("/ws/")
                        || path.equals("/actuator/health")
                        || path.startsWith("/actuator/health/")
                        || path.equals("/actuator/prometheus"));
    }

    static boolean isAmbiguousPath(String path) {
        if (path == null || path.indexOf('\\') >= 0 || path.indexOf('\0') >= 0) {
            return true;
        }
        for (String segment : path.split("/", -1)) {
            if (segment.equals(".") || segment.equals("..") || segment.contains("%2e") || segment.contains("%2E")) {
                return true;
            }
        }
        return path.contains("//");
    }

    static boolean isSuspectedBot(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return true;
        }
        String normalized = userAgent.toLowerCase(Locale.ROOT);
        return normalized.contains("bot")
                || normalized.contains("crawler")
                || normalized.contains("spider")
                || normalized.contains("scanner");
    }

    private static String boundedIdentity(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String normalized = value.trim();
        return normalized.length() <= 128 ? normalized : Integer.toHexString(normalized.hashCode());
    }

    record Decision(boolean allowed, int status, String message) {
        static Decision allow() {
            return new Decision(true, 200, "");
        }

        static Decision reject(int status, String message) {
            return new Decision(false, status, message);
        }

        static Decision rateLimited() {
            return reject(429, "Too Many Requests");
        }
    }

    private record Window(AtomicInteger count, Instant expiresAt) {}
}
