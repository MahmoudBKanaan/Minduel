package com.minduel.common.feature;

import com.minduel.common.time.TimeProvider;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Evaluates emergency kill switches before normal feature flags (BR-054 / D-031) and returns stable
 * degraded-mode reasons when a gate blocks the requested capability.
 *
 * <p>When the kill-switch cache is stale, the last known switches remain in force (fail closed) and
 * decisions are marked as {@code staleCacheFallback}. If no durable snapshot was ever loaded, live
 * capabilities fail closed with {@link #REASON_STALE_CACHE_FAILSAFE}.
 */
public final class FeatureGateService {
    /** Stable machine-readable degraded-mode reasons (safe for clients / ops). */
    public static final String REASON_KILL_SWITCH = "KILL_SWITCH_ACTIVE";

    public static final String REASON_FEATURE_DISABLED = "FEATURE_DISABLED";
    public static final String REASON_UNKNOWN_FEATURE = "UNKNOWN_FEATURE";
    public static final String REASON_MAINTENANCE = "MAINTENANCE_MODE";
    public static final String REASON_NEW_BATTLES_DISABLED = "NEW_BATTLES_DISABLED";
    public static final String REASON_MATCHMAKING_DISABLED = "MATCHMAKING_DISABLED";
    /** Cache expired and no trusted snapshot is available — deny live work. */
    public static final String REASON_STALE_CACHE_FAILSAFE = "STALE_CACHE_FAILSAFE";

    public static final Duration DEFAULT_CACHE_TTL = Duration.ofSeconds(30);

    private final AtomicReference<KillSwitchCache> killSwitchCache = new AtomicReference<>(KillSwitchCache.empty());
    private final Map<String, Boolean> featureFlags = new ConcurrentHashMap<>();
    private final long killSwitchVersion;
    private final Duration cacheTtl;
    private final TimeProvider timeProvider;

    public FeatureGateService() {
        this(0L, DEFAULT_CACHE_TTL, Instant::now);
    }

    public FeatureGateService(long killSwitchVersion) {
        this(killSwitchVersion, DEFAULT_CACHE_TTL, Instant::now);
    }

    public FeatureGateService(long killSwitchVersion, Duration cacheTtl, TimeProvider timeProvider) {
        this.killSwitchVersion = killSwitchVersion;
        this.cacheTtl = Objects.requireNonNull(cacheTtl, "cacheTtl");
        this.timeProvider = Objects.requireNonNull(timeProvider, "timeProvider");
        if (cacheTtl.isNegative() || cacheTtl.isZero()) {
            throw new IllegalArgumentException("cacheTtl must be positive");
        }
    }

    /** Replaces the kill-switch snapshot (typically loaded from PostgreSQL and cached in Redis). */
    public void replaceKillSwitches(Map<String, Boolean> switches) {
        replaceKillSwitches(switches, timeProvider.now());
    }

    public void replaceActiveKillSwitches(Set<KillSwitch> switches) {
        Objects.requireNonNull(switches, "switches");
        Map<String, Boolean> snapshot = new LinkedHashMap<>();
        for (KillSwitch killSwitch : KillSwitch.values()) {
            snapshot.put(killSwitch.configurationKey(), switches.contains(killSwitch));
        }
        replaceKillSwitches(snapshot);
    }

    public void replaceKillSwitches(Map<String, Boolean> switches, Instant loadedAt) {
        Objects.requireNonNull(switches, "switches");
        Objects.requireNonNull(loadedAt, "loadedAt");
        Map<String, Boolean> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Boolean> entry : switches.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                continue;
            }
            copy.put(normalize(entry.getKey()), Boolean.TRUE.equals(entry.getValue()));
        }
        killSwitchCache.set(new KillSwitchCache(Collections.unmodifiableMap(copy), loadedAt, true));
    }

    /**
     * Marks the in-memory cache as expired without clearing last-known switches (simulates Redis TTL
     * loss while retaining fail-closed last snapshot).
     */
    public void markKillSwitchCacheStale() {
        KillSwitchCache current = killSwitchCache.get();
        Instant staleAsOf = timeProvider.now().minus(cacheTtl).minusMillis(1);
        killSwitchCache.set(new KillSwitchCache(current.switches(), staleAsOf, current.everLoaded()));
    }

    /** Clears all kill-switch state (no durable snapshot). */
    public void clearKillSwitchCache() {
        killSwitchCache.set(KillSwitchCache.empty());
    }

    public void setFeatureFlag(String featureKey, boolean enabled) {
        featureFlags.put(normalize(featureKey), enabled);
    }

    public void clearFeatureFlag(String featureKey) {
        featureFlags.remove(normalize(featureKey));
    }

    public long killSwitchVersion() {
        return killSwitchVersion;
    }

    public Duration cacheTtl() {
        return cacheTtl;
    }

    public boolean isKillSwitchCacheStale() {
        return killSwitchCache.get().isStale(timeProvider.now(), cacheTtl);
    }

    public Map<String, Boolean> killSwitchesSnapshot() {
        return killSwitchCache.get().switches();
    }

    /**
     * Evaluates access for {@code featureKey}. Kill switches are checked first and override feature
     * flags when active. Stale cache uses last-known switches or failsafe deny.
     */
    public GateDecision evaluate(String featureKey) {
        Objects.requireNonNull(featureKey, "featureKey");
        String key = normalize(featureKey);
        KillSwitchCache cache = killSwitchCache.get();
        boolean stale = cache.isStale(timeProvider.now(), cacheTtl);

        if (stale && !cache.everLoaded()) {
            return GateDecision.denied(key, REASON_STALE_CACHE_FAILSAFE, true, true);
        }

        Optional<String> killReason = killSwitchReason(key, cache.switches());
        if (killReason.isPresent()) {
            return GateDecision.denied(key, killReason.get(), true, stale);
        }

        if (stale && isLiveCapability(key)) {
            // Fail closed for live paths when cache is stale even if last snapshot had switches off.
            return GateDecision.denied(key, REASON_STALE_CACHE_FAILSAFE, true, true);
        }

        Boolean flag = featureFlags.get(key);
        if (flag == null) {
            return GateDecision.denied(key, REASON_UNKNOWN_FEATURE, false, stale);
        }
        if (!flag) {
            return GateDecision.denied(key, REASON_FEATURE_DISABLED, false, stale);
        }
        return GateDecision.allowed(key, stale);
    }

    public boolean isAllowed(String featureKey) {
        return evaluate(featureKey).allowed();
    }

    private static boolean isLiveCapability(String featureKey) {
        return featureKey.contains("battle")
                || featureKey.contains("match")
                || featureKey.contains("queue")
                || featureKey.equals("live")
                || featureKey.startsWith("live.");
    }

    private Optional<String> killSwitchReason(String featureKey, Map<String, Boolean> switches) {
        for (KillSwitch killSwitch : KillSwitch.values()) {
            if (isActive(switches, killSwitch.configurationKey()) && killSwitch.affects(featureKey)) {
                return Optional.of(killSwitch == KillSwitch.MAINTENANCE_MODE ? REASON_MAINTENANCE : REASON_KILL_SWITCH);
            }
        }
        if (isActive(switches, "maintenance") || isActive(switches, "ks-maintenance")) {
            return Optional.of(REASON_MAINTENANCE);
        }
        if (featureKey.contains("battle")
                || featureKey.contains("match")
                || featureKey.equals("live")
                || featureKey.startsWith("live.")) {
            if (isActive(switches, "ks-new-battles") || isActive(switches, "new_battles")) {
                return Optional.of(REASON_NEW_BATTLES_DISABLED);
            }
            if (isActive(switches, "ks-matchmaking") || isActive(switches, "matchmaking")) {
                return Optional.of(REASON_MATCHMAKING_DISABLED);
            }
        }
        if (isActive(switches, "kill." + featureKey) || isActive(switches, featureKey + ".kill")) {
            return Optional.of(REASON_KILL_SWITCH);
        }
        if (isActive(switches, featureKey) && isKillNamed(featureKey)) {
            return Optional.of(REASON_KILL_SWITCH);
        }
        for (Map.Entry<String, Boolean> entry : switches.entrySet()) {
            if (!Boolean.TRUE.equals(entry.getValue())) {
                continue;
            }
            String switchKey = entry.getKey();
            if (switchKey.startsWith("kill.") && switchKey.substring(5).equals(featureKey)) {
                return Optional.of(REASON_KILL_SWITCH);
            }
        }
        return Optional.empty();
    }

    private static boolean isKillNamed(String key) {
        return key.startsWith("ks-") || key.startsWith("kill.");
    }

    private static boolean isActive(Map<String, Boolean> switches, String key) {
        return Boolean.TRUE.equals(switches.get(normalize(key)));
    }

    private static String normalize(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }

    private record KillSwitchCache(Map<String, Boolean> switches, Instant loadedAt, boolean everLoaded) {
        static KillSwitchCache empty() {
            return new KillSwitchCache(Map.of(), Instant.EPOCH, false);
        }

        boolean isStale(Instant now, Duration ttl) {
            if (!everLoaded) {
                return true;
            }
            // Stale when now is at or after loadedAt + ttl.
            return !now.isBefore(loadedAt.plus(ttl));
        }
    }

    public record GateDecision(
            String featureKey, boolean allowed, String reason, boolean killSwitchOverride, boolean staleCacheFallback) {
        public GateDecision {
            Objects.requireNonNull(featureKey, "featureKey");
            if (!allowed) {
                Objects.requireNonNull(reason, "reason");
            }
        }

        public static GateDecision allowed(String featureKey, boolean staleCacheFallback) {
            return new GateDecision(featureKey, true, null, false, staleCacheFallback);
        }

        public static GateDecision denied(
                String featureKey, String reason, boolean killSwitchOverride, boolean staleCacheFallback) {
            return new GateDecision(featureKey, false, reason, killSwitchOverride, staleCacheFallback);
        }

        /** Stable degraded-mode summary safe for API clients. */
        public Map<String, Object> degradedModeView() {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("featureKey", featureKey);
            view.put("allowed", allowed);
            view.put("staleCacheFallback", staleCacheFallback);
            if (!allowed) {
                view.put("reason", reason);
                view.put("killSwitchOverride", killSwitchOverride);
                view.put("degraded", true);
            }
            return Collections.unmodifiableMap(view);
        }
    }
}
