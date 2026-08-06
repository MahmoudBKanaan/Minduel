package com.minduel.common.feature;

import java.util.Locale;
import java.util.Set;

/** Controlled emergency switches defined by KB §18.4. */
public enum KillSwitch {
    RANDOM_MATCHING(Set.of("random_matching", "random.matching", "random-queue")),
    COMPETITION_QUEUES(Set.of("competition_queues", "competition.queues", "competition-queue")),
    NEW_BATTLES(Set.of("new_battles", "new.battles", "battle.create")),
    MEDIA_GRANTS(Set.of("media_grants", "media.grants", "media-grant")),
    PEER_SCORING(Set.of("peer_scoring", "peer.scoring", "peer-score")),
    PROGRESSION(Set.of("progression", "progression.apply", "progression.reconcile")),
    CATALOGUE(Set.of("catalogue", "catalogue.dynamic", "catalogue-recommendations")),
    OPTIONAL_ANALYTICS(Set.of("optional_analytics", "optional.analytics", "analytics.optional")),
    MAINTENANCE_MODE(Set.of("*"));

    private final Set<String> featureAliases;

    KillSwitch(Set<String> featureAliases) {
        this.featureAliases = featureAliases;
    }

    public String configurationKey() {
        return name();
    }

    public boolean affects(String featureKey) {
        String normalized = normalize(featureKey);
        return this == MAINTENANCE_MODE
                || featureAliases.stream()
                        .map(KillSwitch::normalize)
                        .anyMatch(alias -> normalized.equals(alias)
                                || normalized.startsWith(alias + ".")
                                || normalized.startsWith(alias + "_"));
    }

    public static String normalize(String key) {
        return key.trim().toLowerCase(Locale.ROOT).replace('-', '_');
    }
}
