package com.minduel.matchmaking.domain;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Exact queue partition key (KB §11.1):
 *
 * <pre>
 * queue:{language}:{mode}:{competitionVersionOrRandom}:{protocolTier}:{regionGroup}
 * </pre>
 *
 * Hard filters run before similarity; partitions never mix languages or modes.
 */
public final class QueuePartition {
    public static final String RANDOM_SLOT = "RANDOM";
    public static final String KEY_PREFIX = "queue";

    private static final Pattern LANGUAGE = Pattern.compile("^(en|ar)$");
    private static final Pattern PROTOCOL_TIER = Pattern.compile("^[A-Za-z0-9._-]{1,40}$");
    private static final Pattern REGION_GROUP = Pattern.compile("^[A-Za-z0-9._-]{1,40}$");

    private final String language;
    private final QueueMode mode;
    private final UUID competitionVersionId;
    private final String protocolTier;
    private final String regionGroup;
    private final String key;

    private QueuePartition(
            String language,
            QueueMode mode,
            UUID competitionVersionId,
            String protocolTier,
            String regionGroup,
            String key) {
        this.language = language;
        this.mode = mode;
        this.competitionVersionId = competitionVersionId;
        this.protocolTier = protocolTier;
        this.regionGroup = regionGroup;
        this.key = key;
    }

    /**
     * Constructs a partition from language, mode, competition version id or RANDOM, protocol tier and
     * approved region group.
     *
     * @param language {@code en} or {@code ar}
     * @param mode {@link QueueMode#RANDOM} or {@link QueueMode#COMPETITION}
     * @param competitionVersionId required for COMPETITION; must be null for RANDOM
     * @param protocolTier client protocol compatibility tier (versioned allow-list token)
     * @param regionGroup coarse approved media/region group (never nationality or exact location)
     */
    public static QueuePartition of(
            String language, QueueMode mode, UUID competitionVersionId, String protocolTier, String regionGroup) {
        Objects.requireNonNull(mode, "mode");
        String lang = requireLanguage(language);
        String tier = requireToken(protocolTier, "protocolTier", PROTOCOL_TIER);
        String region = requireToken(regionGroup, "regionGroup", REGION_GROUP);

        String modeSlot;
        UUID competitionId;
        if (mode == QueueMode.RANDOM) {
            if (competitionVersionId != null) {
                throw new IllegalArgumentException("RANDOM partition must not include competitionVersionId");
            }
            modeSlot = RANDOM_SLOT;
            competitionId = null;
        } else if (mode == QueueMode.COMPETITION) {
            if (competitionVersionId == null) {
                throw new IllegalArgumentException("COMPETITION partition requires competitionVersionId");
            }
            competitionId = competitionVersionId;
            modeSlot = competitionId.toString();
        } else {
            throw new IllegalArgumentException("unsupported queue mode");
        }

        String key = String.join(":", KEY_PREFIX, lang, mode.name(), modeSlot, tier, region);
        return new QueuePartition(lang, mode, competitionId, tier, region, key);
    }

    public static QueuePartition random(String language, String protocolTier, String regionGroup) {
        return of(language, QueueMode.RANDOM, null, protocolTier, regionGroup);
    }

    public static QueuePartition competition(
            String language, UUID competitionVersionId, String protocolTier, String regionGroup) {
        return of(language, QueueMode.COMPETITION, competitionVersionId, protocolTier, regionGroup);
    }

    /** Parses a previously constructed partition key. */
    public static QueuePartition parseKey(String rawKey) {
        Objects.requireNonNull(rawKey, "key");
        String[] parts = rawKey.strip().split(":");
        if (parts.length != 6 || !KEY_PREFIX.equals(parts[0])) {
            throw new IllegalArgumentException("invalid queue partition key");
        }
        QueueMode mode = QueueMode.parse(parts[2]);
        UUID competitionVersionId = null;
        if (mode == QueueMode.RANDOM) {
            if (!RANDOM_SLOT.equals(parts[3])) {
                throw new IllegalArgumentException("RANDOM partition slot must be RANDOM");
            }
        } else {
            competitionVersionId = UUID.fromString(parts[3]);
        }
        return of(parts[1], mode, competitionVersionId, parts[4], parts[5]);
    }

    public String language() {
        return language;
    }

    public QueueMode mode() {
        return mode;
    }

    public UUID competitionVersionId() {
        return competitionVersionId;
    }

    public String protocolTier() {
        return protocolTier;
    }

    public String regionGroup() {
        return regionGroup;
    }

    /** Canonical Redis/server partition key. */
    public String key() {
        return key;
    }

    public boolean isRandom() {
        return mode == QueueMode.RANDOM;
    }

    public boolean isCompetition() {
        return mode == QueueMode.COMPETITION;
    }

    public boolean sameLanguage(String otherLanguage) {
        return language.equals(requireLanguage(otherLanguage));
    }

    private static String requireLanguage(String language) {
        String normalized = Objects.requireNonNull(language, "language").strip().toLowerCase(Locale.ROOT);
        if (!LANGUAGE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        return normalized;
    }

    private static String requireToken(String value, String name, Pattern pattern) {
        String normalized = Objects.requireNonNull(value, name).strip();
        if (!pattern.matcher(normalized).matches()) {
            throw new IllegalArgumentException(name + " is invalid");
        }
        return normalized;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof QueuePartition that)) {
            return false;
        }
        return key.equals(that.key);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    public String toString() {
        return key;
    }
}
