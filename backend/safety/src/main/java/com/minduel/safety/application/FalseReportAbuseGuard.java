package com.minduel.safety.application;

import com.minduel.safety.application.ReportRateLimitService.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Safeguards against false-report / report-spam abuse (KB report spam row / abuse simulations).
 *
 * <p>Rate-limit exhaustion and coordinated-target signals raise human-review flags only. Automated
 * sanctions for suspected false reporting are never applied without human review.
 */
@Service
public final class FalseReportAbuseGuard {
    /** Consecutive ordinary-path rate-limit hits that open a human-review flag (internal). */
    public static final int DEFAULT_HITS_BEFORE_HUMAN_REVIEW = 3;

    public enum SignalKind {
        ORDINARY_RATE_LIMIT_HIT,
        CRITICAL_PATH_RATE_LIMIT_HIT,
        COORDINATED_TARGET_PATTERN,
        LOW_CONFIRMATION_PATTERN
    }

    public record AbuseSignal(UUID accountId, SignalKind kind, Instant at, boolean requiresHumanReview) {}

    public record ReviewFlag(UUID accountId, Instant openedAt, List<AbuseSignal> signals) {
        public ReviewFlag {
            signals = List.copyOf(signals);
        }
    }

    private final Clock clock;
    private final int hitsBeforeHumanReview;
    private final Map<UUID, Integer> ordinaryLimitHits = new ConcurrentHashMap<>();
    private final Map<UUID, ReviewFlag> openFlags = new ConcurrentHashMap<>();
    private final List<AbuseSignal> history = new ArrayList<>();

    @org.springframework.beans.factory.annotation.Autowired
    public FalseReportAbuseGuard(Clock clock) {
        this(clock, DEFAULT_HITS_BEFORE_HUMAN_REVIEW);
    }

    public FalseReportAbuseGuard(Clock clock, int hitsBeforeHumanReview) {
        this.clock = Objects.requireNonNull(clock, "clock");
        if (hitsBeforeHumanReview < 1) {
            throw new IllegalArgumentException("hitsBeforeHumanReview must be >= 1");
        }
        this.hitsBeforeHumanReview = hitsBeforeHumanReview;
    }

    /** Hard product rule: false-report suspicion alone never auto-sanctions. */
    public boolean mayApplyAutomatedSanctionForFalseReporting() {
        return false;
    }

    public boolean requiresHumanReviewBeforeSanction() {
        return true;
    }

    /**
     * Records a rate-limit denial and may open a human-review flag after repeated ordinary-path
     * hits.
     */
    public AbuseSignal onRateLimitDenied(UUID accountId, Path path) {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(path, "path");
        Instant now = clock.instant();
        SignalKind kind = path == Path.CRITICAL_THREAT
                ? SignalKind.CRITICAL_PATH_RATE_LIMIT_HIT
                : SignalKind.ORDINARY_RATE_LIMIT_HIT;

        boolean humanReview = false;
        if (path == Path.ORDINARY) {
            int hits = ordinaryLimitHits.merge(accountId, 1, Integer::sum);
            humanReview = hits >= hitsBeforeHumanReview;
        } else {
            // Critical-path exhaustion is always escalated for staffing / abuse review.
            humanReview = true;
        }

        AbuseSignal signal = new AbuseSignal(accountId, kind, now, humanReview);
        synchronized (history) {
            history.add(signal);
        }
        if (humanReview) {
            openFlags.compute(accountId, (id, existing) -> {
                List<AbuseSignal> signals = new ArrayList<>();
                if (existing != null) {
                    signals.addAll(existing.signals());
                }
                signals.add(signal);
                Instant opened = existing != null ? existing.openedAt() : now;
                return new ReviewFlag(id, opened, List.copyOf(signals));
            });
        }
        return signal;
    }

    public AbuseSignal onCoordinatedTargetPattern(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        Instant now = clock.instant();
        AbuseSignal signal = new AbuseSignal(accountId, SignalKind.COORDINATED_TARGET_PATTERN, now, true);
        synchronized (history) {
            history.add(signal);
        }
        openFlags.compute(accountId, (id, existing) -> {
            List<AbuseSignal> signals = new ArrayList<>();
            if (existing != null) {
                signals.addAll(existing.signals());
            }
            signals.add(signal);
            Instant opened = existing != null ? existing.openedAt() : now;
            return new ReviewFlag(id, opened, List.copyOf(signals));
        });
        return signal;
    }

    public boolean hasOpenHumanReviewFlag(UUID accountId) {
        return openFlags.containsKey(accountId);
    }

    public OptionalReviewFlag findOpenFlag(UUID accountId) {
        ReviewFlag flag = openFlags.get(accountId);
        return flag == null ? OptionalReviewFlag.empty() : OptionalReviewFlag.of(flag);
    }

    public List<AbuseSignal> historySnapshot() {
        synchronized (history) {
            return List.copyOf(history);
        }
    }

    /** Tiny optional wrapper to avoid Optional import noise in call sites if preferred. */
    public record OptionalReviewFlag(ReviewFlag flag) {
        public static OptionalReviewFlag empty() {
            return new OptionalReviewFlag(null);
        }

        public static OptionalReviewFlag of(ReviewFlag flag) {
            return new OptionalReviewFlag(Objects.requireNonNull(flag));
        }

        public boolean isPresent() {
            return flag != null;
        }
    }
}
