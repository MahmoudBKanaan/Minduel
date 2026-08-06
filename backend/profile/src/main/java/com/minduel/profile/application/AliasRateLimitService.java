package com.minduel.profile.application;

import com.minduel.profile.config.AliasRateLimitProperties;
import com.minduel.profile.domain.AliasHistory;
import com.minduel.profile.domain.AliasHistoryRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Enforces alias change rate limit (3 / 30 days by default) and exposes only a coarse cooldown
 * timestamp to clients — never remaining attempt counts or exact event times (KB FR-054).
 */
@Service
public class AliasRateLimitService {
    private final AliasHistoryRepository aliasHistory;
    private final AliasRateLimitProperties properties;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public AliasRateLimitService(
            AliasHistoryRepository aliasHistory, AliasRateLimitProperties properties, Clock clock) {
        this.aliasHistory = Objects.requireNonNull(aliasHistory, "aliasHistory");
        this.properties = Objects.requireNonNull(properties, "properties");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public AliasRateLimitService(AliasHistoryRepository aliasHistory, Clock clock) {
        this(aliasHistory, AliasRateLimitProperties.productionDefaults(), clock);
    }

    /** True when another alias change is allowed at the current clock instant. */
    public boolean isChangeAllowed(UUID accountId) {
        return coarseCooldownEndsAt(accountId).isEmpty();
    }

    /**
     * When present, the client may surface a cooldown ending at this instant. The value is rounded
     * up to the configured coarse resolution so residual quota and exact history timestamps are not
     * leaked.
     */
    public Optional<Instant> coarseCooldownEndsAt(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        Instant now = clock.instant();
        Instant windowStart = now.minus(properties.window());
        List<Instant> recent = aliasHistory.findRecentByAccount(accountId).stream()
                .map(AliasHistory::changedAt)
                .filter(at -> !at.isBefore(windowStart))
                .sorted()
                .toList();
        if (recent.size() < properties.maxChanges()) {
            return Optional.empty();
        }
        // Oldest change in the saturated window must age out before the next change is allowed.
        Instant earliest = recent.get(recent.size() - properties.maxChanges());
        Instant exactRelease = earliest.plus(properties.window());
        if (!exactRelease.isAfter(now)) {
            return Optional.empty();
        }
        return Optional.of(coarsenUp(exactRelease, properties.clientCoarseResolution()));
    }

    public void requireChangeAllowed(UUID accountId) {
        if (!isChangeAllowed(accountId)) {
            throw new ObjectForbiddenException();
        }
    }

    /**
     * Coarse client DTO: only {@code cooldownEndsAt} (nullable). Never includes remaining quota or
     * window counters.
     */
    public record CoarseAliasCooldownView(Instant cooldownEndsAt) {
        public static CoarseAliasCooldownView none() {
            return new CoarseAliasCooldownView(null);
        }

        public static CoarseAliasCooldownView until(Instant cooldownEndsAt) {
            return new CoarseAliasCooldownView(Objects.requireNonNull(cooldownEndsAt, "cooldownEndsAt"));
        }

        public boolean isCoolingDown() {
            return cooldownEndsAt != null;
        }
    }

    public CoarseAliasCooldownView clientView(UUID accountId) {
        return coarseCooldownEndsAt(accountId)
                .map(CoarseAliasCooldownView::until)
                .orElseGet(CoarseAliasCooldownView::none);
    }

    static Instant coarsenUp(Instant instant, Duration resolution) {
        if (resolution.equals(Duration.ofHours(1))) {
            Instant hour = instant.truncatedTo(ChronoUnit.HOURS);
            return hour.equals(instant) ? hour : hour.plus(1, ChronoUnit.HOURS);
        }
        if (resolution.equals(Duration.ofDays(1))) {
            Instant day = instant.truncatedTo(ChronoUnit.DAYS);
            return day.equals(instant) ? day : day.plus(1, ChronoUnit.DAYS);
        }
        long seconds = resolution.getSeconds();
        if (seconds <= 0) {
            return instant;
        }
        long epoch = instant.getEpochSecond();
        long roundedUp = ((epoch + seconds - 1) / seconds) * seconds;
        return Instant.ofEpochSecond(roundedUp);
    }
}
