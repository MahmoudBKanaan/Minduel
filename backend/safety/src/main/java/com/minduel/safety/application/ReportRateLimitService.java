package com.minduel.safety.application;

import com.minduel.safety.config.ReportRateLimitProperties;
import com.minduel.safety.domain.ReportReason;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Enforces per-account report creation limits with a separately protected critical-threat path (KB
 * anti-abuse: 10/day ordinary; severe emergency path separate).
 *
 * <p>Never expose numeric thresholds, remaining quota or exact window boundaries to clients.
 */
@Service
public final class ReportRateLimitService {
    /**
     * Stable user-facing copy (EN). Must not mention counts, "per day", or configuration values.
     * Localisation keys may map this message; never interpolate limits.
     */
    public static final String SAFE_USER_FACING_MESSAGE =
            "You cannot submit more reports right now. Please try again later.";

    /** Stable problem / i18n code — not a threshold. */
    public static final String SAFE_ERROR_CODE = "REPORT_RATE_LIMITED";

    public enum Path {
        ORDINARY,
        CRITICAL_THREAT
    }

    public record Acquisition(
            Path path, boolean allowed, int usedInWindow, Optional<Instant> coarseCooldownEndsAt) {}

    private final ReportRateLimitProperties properties;
    private final Clock clock;
    /** accountId|path → submission instants (newest last). */
    private final Map<String, List<Instant>> submissions = new ConcurrentHashMap<>();

    public ReportRateLimitService(ReportRateLimitProperties properties, Clock clock) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public ReportRateLimitService(Clock clock) {
        this(ReportRateLimitProperties.productionDefaults(), clock);
    }

    public Path pathFor(ReportReason reason) {
        Objects.requireNonNull(reason, "reason");
        return isCriticalThreatReason(reason) ? Path.CRITICAL_THREAT : Path.ORDINARY;
    }

    public static boolean isCriticalThreatReason(ReportReason reason) {
        Objects.requireNonNull(reason, "reason");
        return switch (reason) {
            case THREAT, SELF_HARM_RISK, ILLEGAL_ACTIVITY -> true;
            default -> false;
        };
    }

    /**
     * Records a successful attempt when allowed; throws {@link ReportRateLimitedException} when the
     * path budget for the account is exhausted.
     */
    public Acquisition requireAllowedAndRecord(UUID accountId, ReportReason reason) {
        Acquisition acquisition = tryAcquire(accountId, reason);
        if (!acquisition.allowed()) {
            throw new ReportRateLimitedException();
        }
        return acquisition;
    }

    public Acquisition tryAcquire(UUID accountId, ReportReason reason) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(reason, "reason");
        Path path = pathFor(reason);
        Instant now = clock.instant();
        Duration window = windowFor(path);
        int limit = limitFor(path);
        Instant windowStart = now.minus(window);

        String key = key(accountId, path);
        List<Instant> pruned = submissions.compute(key, (k, existing) -> {
            List<Instant> next = new ArrayList<>();
            if (existing != null) {
                for (Instant at : existing) {
                    if (!at.isBefore(windowStart)) {
                        next.add(at);
                    }
                }
            }
            return next;
        });

        int used = pruned.size();
        if (used >= limit) {
            Instant earliest = pruned.get(0);
            Instant exactRelease = earliest.plus(window);
            Instant coarse = coarsenUp(exactRelease, properties.clientCoarseResolution());
            return new Acquisition(path, false, used, Optional.of(coarse));
        }
        pruned.add(now);
        return new Acquisition(path, true, used + 1, Optional.empty());
    }

    public int usedInWindow(UUID accountId, Path path) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(path, "path");
        Instant now = clock.instant();
        Instant windowStart = now.minus(windowFor(path));
        List<Instant> list = submissions.getOrDefault(key(accountId, path), List.of());
        int count = 0;
        for (Instant at : list) {
            if (!at.isBefore(windowStart)) {
                count++;
            }
        }
        return count;
    }

    public ReportRateLimitProperties properties() {
        return properties;
    }

    /**
     * Asserts a candidate user-facing string does not leak security configuration numbers such as
     * the ordinary limit or the word pattern for exact daily quotas.
     */
    public static boolean isSafeUserFacingText(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        // Reject explicit threshold disclosure patterns
        if (lower.matches(".*\\b10\\s*/\\s*day\\b.*")) {
            return false;
        }
        if (lower.contains(Integer.toString(ReportRateLimitProperties.DEFAULT_ORDINARY_LIMIT_PER_WINDOW)
                + "/day")) {
            return false;
        }
        if (lower.contains("remaining reports") || lower.contains("reports left")) {
            return false;
        }
        // Safe message must not embed the configured ordinary limit as a standalone quota claim
        String limitToken = Integer.toString(propertiesDefaultOrdinaryLimit());
        if (lower.matches(".*\\b" + limitToken + "\\s+(reports?|per\\s+day).*")) {
            return false;
        }
        return true;
    }

    private static int propertiesDefaultOrdinaryLimit() {
        return ReportRateLimitProperties.DEFAULT_ORDINARY_LIMIT_PER_WINDOW;
    }

    private int limitFor(Path path) {
        return path == Path.CRITICAL_THREAT
                ? properties.criticalThreatLimitPerWindow()
                : properties.ordinaryLimitPerWindow();
    }

    private Duration windowFor(Path path) {
        return path == Path.CRITICAL_THREAT
                ? properties.criticalThreatWindow()
                : properties.ordinaryWindow();
    }

    private static String key(UUID accountId, Path path) {
        return accountId + "|" + path.name();
    }

    static Instant coarsenUp(Instant exact, Duration resolution) {
        Objects.requireNonNull(exact, "exact");
        Objects.requireNonNull(resolution, "resolution");
        long resSeconds = resolution.getSeconds();
        if (resSeconds <= 0) {
            return exact;
        }
        long epoch = exact.getEpochSecond();
        long coarsened = ((epoch + resSeconds - 1) / resSeconds) * resSeconds;
        return Instant.ofEpochSecond(coarsened);
    }
}
