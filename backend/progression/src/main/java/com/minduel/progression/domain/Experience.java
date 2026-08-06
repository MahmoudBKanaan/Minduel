package com.minduel.progression.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Bounded progression experience total (KB D-015 / BR-033 / §14.6).
 *
 * <p>Stored and computed as {@link BigDecimal} with scale 2. Valid range is {@code 0.00} inclusive
 * through {@code 1000.00} inclusive. Addition is exact when the sum remains in range; clamp addition
 * caps at the lifetime maximum.
 */
public final class Experience {
    public static final int SCALE = 2;
    public static final BigDecimal MIN = new BigDecimal("0.00");
    public static final BigDecimal MAX = new BigDecimal("1000.00");

    private final BigDecimal value;

    private Experience(BigDecimal value) {
        this.value = value;
    }

    /** Zero experience ({@code 0.00}). */
    public static Experience zero() {
        return new Experience(MIN);
    }

    /**
     * Parses and validates a total or gain amount in {@code 0.00..1000.00} at scale 2.
     *
     * @throws IllegalArgumentException if null, wrong scale after normalisation, or out of range
     */
    public static Experience of(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount");
        final BigDecimal normalised;
        try {
            normalised = amount.setScale(SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("experience must have at most two fractional digits", ex);
        }
        if (normalised.compareTo(MIN) < 0 || normalised.compareTo(MAX) > 0) {
            throw new IllegalArgumentException("experience must be between 0.00 and 1000.00 inclusive");
        }
        return new Experience(normalised);
    }

    /**
     * Parses a decimal string (e.g. {@code "12.50"}) into a validated experience value.
     *
     * @throws IllegalArgumentException if the value cannot be represented exactly at scale 2 or is
     *     out of range
     */
    public static Experience of(String amount) {
        Objects.requireNonNull(amount, "amount");
        try {
            return of(new BigDecimal(amount.strip()));
        } catch (NumberFormatException | ArithmeticException ex) {
            throw new IllegalArgumentException("experience must be a scale-2 decimal in 0.00..1000.00", ex);
        }
    }

    public BigDecimal value() {
        return value;
    }

    public boolean isZero() {
        return value.compareTo(MIN) == 0;
    }

    public boolean isAtCap() {
        return value.compareTo(MAX) == 0;
    }

    /**
     * Exact addition. Fails if the sum would exceed {@link #MAX} or fall below {@link #MIN}.
     *
     * @throws IllegalArgumentException if the result is out of range
     */
    public Experience addExact(Experience other) {
        Objects.requireNonNull(other, "other");
        BigDecimal sum = value.add(other.value).setScale(SCALE, RoundingMode.UNNECESSARY);
        if (sum.compareTo(MIN) < 0 || sum.compareTo(MAX) > 0) {
            throw new IllegalArgumentException("exact experience sum is outside 0.00..1000.00");
        }
        return new Experience(sum);
    }

    /**
     * Exact addition of a non-negative delta already at scale 2 and within {@code 0.00..1000.00}.
     *
     * @throws IllegalArgumentException if the delta is invalid or the sum exceeds the cap
     */
    public Experience addExact(BigDecimal delta) {
        return addExact(of(delta));
    }

    /**
     * Adds {@code other} and clamps the result to {@link #MAX} (and never below {@link #MIN}).
     * Implements {@code NewExperience = min(1000.00, Previous + Gain)} (KB §14.6).
     */
    public Experience addClamped(Experience other) {
        Objects.requireNonNull(other, "other");
        BigDecimal sum = value.add(other.value).setScale(SCALE, RoundingMode.UNNECESSARY);
        if (sum.compareTo(MIN) < 0) {
            return zero();
        }
        if (sum.compareTo(MAX) > 0) {
            return new Experience(MAX);
        }
        return new Experience(sum);
    }

    /**
     * Adds a non-negative gain and clamps to the lifetime cap.
     *
     * @param gain must be a scale-2 value in {@code 0.00..1000.00}
     */
    public Experience addClamped(BigDecimal gain) {
        return addClamped(of(gain));
    }

    /**
     * Room remaining under the cap: {@code max(0, 1000.00 - this)}.
     *
     * <p>Useful when computing the applied award amount so {@code newTotal = previous + amount}
     * holds under the DB check constraint.
     */
    public Experience remainingToCap() {
        return new Experience(MAX.subtract(value).setScale(SCALE, RoundingMode.UNNECESSARY));
    }

    /**
     * Applied delta when adding {@code gain} under the cap: {@code min(gain, remainingToCap())}.
     */
    public Experience clampedDelta(Experience gain) {
        Objects.requireNonNull(gain, "gain");
        Experience remaining = remainingToCap();
        return gain.value.compareTo(remaining.value) <= 0 ? gain : remaining;
    }

    public int compareTo(Experience other) {
        Objects.requireNonNull(other, "other");
        return value.compareTo(other.value);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof Experience that)) {
            return false;
        }
        return value.compareTo(that.value) == 0;
    }

    @Override
    public int hashCode() {
        return value.stripTrailingZeros().hashCode();
    }

    @Override
    public String toString() {
        return value.toPlainString();
    }
}
