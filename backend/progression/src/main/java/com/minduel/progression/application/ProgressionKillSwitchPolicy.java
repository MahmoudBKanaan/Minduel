package com.minduel.progression.application;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import org.springframework.stereotype.Component;

/**
 * Operational progression kill switch (KB FR-047 / BR-054 / §14.6 finalisation).
 *
 * <p>When progression is disabled, battle finalisation still stores a unique {@code PENDING}
 * experience award, but participant totals and titles must not change until the switch is cleared
 * and pending awards are applied.
 */
@Component
public final class ProgressionKillSwitchPolicy {
    public static final String SWITCH_KEY = "ks-progression";
    public static final String FEATURE_KEY = "progression";
    public static final String ALTERNATE_KILL_KEY = "kill.progression";

    /** How an award should be persisted when the kill switch is evaluated. */
    public enum Disposition {
        /** Insert award as {@code APPLIED} and update visible progression totals. */
        APPLY_VISIBLE,
        /** Insert award as {@code PENDING}; leave visible totals unchanged. */
        HOLD_PENDING
    }

    private final BooleanSupplier progressionEnabled;

    /** Defaults to progression enabled (open for awards). */
    @org.springframework.beans.factory.annotation.Autowired
    public ProgressionKillSwitchPolicy() {
        this(() -> true);
    }

    public ProgressionKillSwitchPolicy(BooleanSupplier progressionEnabled) {
        this.progressionEnabled = Objects.requireNonNull(progressionEnabled, "progressionEnabled");
    }

    /**
     * Builds a policy from an explicit enabled flag.
     *
     * @param enabled {@code false} means the kill switch is active / progression disabled
     */
    public static ProgressionKillSwitchPolicy enabled(boolean enabled) {
        return new ProgressionKillSwitchPolicy(() -> enabled);
    }

    /**
     * Builds a policy from a kill-switch map (active switch → progression disabled).
     *
     * <p>Recognises {@code ks-progression}, {@code progression} (when true means kill), and
     * {@code kill.progression}.
     */
    public static ProgressionKillSwitchPolicy fromKillSwitches(Map<String, Boolean> switches) {
        Objects.requireNonNull(switches, "switches");
        boolean killed = isActive(switches, SWITCH_KEY)
                || isActive(switches, ALTERNATE_KILL_KEY)
                || isActive(switches, FEATURE_KEY);
        return new ProgressionKillSwitchPolicy(() -> !killed);
    }

    public boolean isProgressionEnabled() {
        return progressionEnabled.getAsBoolean();
    }

    public boolean isProgressionDisabled() {
        return !isProgressionEnabled();
    }

    public Disposition disposition() {
        return isProgressionEnabled() ? Disposition.APPLY_VISIBLE : Disposition.HOLD_PENDING;
    }

    /**
     * @return {@code true} when a pending award may be applied to visible totals
     */
    public boolean mayApplyVisibleTotalChange() {
        return disposition() == Disposition.APPLY_VISIBLE;
    }

    private static boolean isActive(Map<String, Boolean> switches, String key) {
        Boolean value = switches.get(key);
        if (value == null) {
            value = switches.get(key.toLowerCase(Locale.ROOT));
        }
        return Boolean.TRUE.equals(value);
    }
}
