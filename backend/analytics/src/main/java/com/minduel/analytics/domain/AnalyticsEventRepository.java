package com.minduel.analytics.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalyticsEventRepository {
    /** Appends a minimised analytics event. No update or delete path is exposed. */
    AnalyticsEvent append(AnalyticsEvent event);

    Optional<AnalyticsEvent> findById(UUID id);

    List<AnalyticsEvent> findByEventName(String eventName, Instant occurredFrom);

    List<AnalyticsEvent> findByPseudonym(UUID accountPseudonym, Instant occurredFrom);

    List<AnalyticsEvent> findByConsentClass(String consentClass, Instant occurredFrom);
}
