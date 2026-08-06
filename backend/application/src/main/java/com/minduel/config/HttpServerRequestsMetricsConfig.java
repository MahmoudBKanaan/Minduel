package com.minduel.config;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.config.MeterFilter;
import io.micrometer.core.instrument.config.MeterFilterReply;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.http.server.observation.ServerRequestObservationConvention;

/**
 * Instruments {@link HttpServerRequestsMetrics#METRIC_NAME} with a low-cardinality observation
 * convention and a defence-in-depth {@link MeterFilter} (KB NFR-016 / NFR-037).
 *
 * <p>Allowed tags only: {@code method}, {@code uri} (route template), {@code status} (status class).
 * High-cardinality keys and forbidden values are dropped.
 */
@Configuration
public class HttpServerRequestsMetricsConfig {

    @Bean
    ServerRequestObservationConvention minduelServerRequestObservationConvention() {
        return new MinduelServerRequestObservationConvention();
    }

    /**
     * Ensures only allow-listed tags survive on {@code http.server.requests}, even if another
     * convention or bridge adds extras.
     */
    @Bean
    MeterFilter minduelHttpServerRequestsMeterFilter() {
        return new MeterFilter() {
            @Override
            public MeterFilterReply accept(Meter.Id id) {
                return MeterFilterReply.NEUTRAL;
            }

            @Override
            public Meter.Id map(Meter.Id id) {
                if (!HttpServerRequestsMetrics.METRIC_NAME.equals(id.getName())) {
                    return id;
                }
                List<Tag> kept = new ArrayList<>(3);
                for (Tag tag : id.getTags()) {
                    if (!HttpServerRequestsMetrics.isAllowedLabel(tag.getKey())) {
                        continue;
                    }
                    String value = sanitiseExistingTag(tag.getKey(), tag.getValue());
                    if (HttpServerRequestsMetrics.isForbiddenLabelValue(value)) {
                        value = fallbackFor(tag.getKey());
                    }
                    kept.add(Tag.of(tag.getKey(), value));
                }
                // Guarantee the three allowed keys exist with safe defaults when missing.
                ensure(kept, HttpServerRequestsMetrics.LABEL_METHOD, HttpServerRequestsMetrics.METHOD_OTHER);
                ensure(kept, HttpServerRequestsMetrics.LABEL_URI, HttpServerRequestsMetrics.UNKNOWN_ROUTE);
                ensure(kept, HttpServerRequestsMetrics.LABEL_STATUS, "unknown");
                return id.replaceTags(Tags.of(kept));
            }
        };
    }

    static String sanitiseExistingTag(String key, String value) {
        if (HttpServerRequestsMetrics.LABEL_METHOD.equals(key)) {
            return HttpServerRequestsMetrics.methodLabel(value);
        }
        if (HttpServerRequestsMetrics.LABEL_STATUS.equals(key)) {
            // Accept already-classed values; map numeric codes if a prior filter emitted them.
            if (value != null && value.matches("[1-5]xx")) {
                return value;
            }
            if (value != null && value.matches("[1-5][0-9]{2}")) {
                return HttpServerRequestsMetrics.statusClass(Integer.parseInt(value));
            }
            return "unknown";
        }
        if (HttpServerRequestsMetrics.LABEL_URI.equals(key)) {
            return HttpServerRequestsMetrics.routeTemplate(value, null);
        }
        return value;
    }

    private static String fallbackFor(String key) {
        if (HttpServerRequestsMetrics.LABEL_METHOD.equals(key)) {
            return HttpServerRequestsMetrics.METHOD_OTHER;
        }
        if (HttpServerRequestsMetrics.LABEL_STATUS.equals(key)) {
            return "unknown";
        }
        return HttpServerRequestsMetrics.UNKNOWN_ROUTE;
    }

    private static void ensure(List<Tag> tags, String key, String defaultValue) {
        for (Tag tag : tags) {
            if (key.equals(tag.getKey())) {
                return;
            }
        }
        tags.add(Tag.of(key, defaultValue));
    }

    /**
     * Observation convention that emits only the three allowed low-cardinality tags for
     * {@code http.server.requests}.
     */
    static final class MinduelServerRequestObservationConvention implements ServerRequestObservationConvention {
        @Override
        public String getName() {
            return HttpServerRequestsMetrics.METRIC_NAME;
        }

        @Override
        public KeyValues getLowCardinalityKeyValues(ServerRequestObservationContext context) {
            return KeyValues.of(
                    KeyValue.of(HttpServerRequestsMetrics.LABEL_METHOD, resolveMethod(context)),
                    KeyValue.of(HttpServerRequestsMetrics.LABEL_URI, resolveRoute(context)),
                    KeyValue.of(HttpServerRequestsMetrics.LABEL_STATUS, resolveStatusClass(context)));
        }

        @Override
        public KeyValues getHighCardinalityKeyValues(ServerRequestObservationContext context) {
            // Explicitly empty: no path, query, account, token or note material as high-card tags.
            return KeyValues.empty();
        }

        private static String resolveMethod(ServerRequestObservationContext context) {
            HttpServletRequest request = context.getCarrier();
            String method = request != null ? request.getMethod() : null;
            return HttpServerRequestsMetrics.methodLabel(method);
        }

        /**
         * Spring MVC attribute for the matched path pattern (same string as
         * {@code HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE}).
         */
        private static final String BEST_MATCHING_PATTERN_ATTRIBUTE =
                "org.springframework.web.servlet.HandlerMapping.bestMatchingPattern";

        private static String resolveRoute(ServerRequestObservationContext context) {
            HttpServletRequest request = context.getCarrier();
            String pathPattern = context.getPathPattern();
            Object attributePattern = request != null ? request.getAttribute(BEST_MATCHING_PATTERN_ATTRIBUTE) : null;
            String patternText =
                    firstNonBlank(pathPattern, attributePattern != null ? attributePattern.toString() : null);
            String uri = request != null ? request.getRequestURI() : null;
            return HttpServerRequestsMetrics.routeTemplate(patternText, uri);
        }

        private static String resolveStatusClass(ServerRequestObservationContext context) {
            HttpServletResponse response = context.getResponse();
            return HttpServerRequestsMetrics.statusClassFromResponse(response != null ? response.getStatus() : null);
        }

        private static String firstNonBlank(String a, String b) {
            if (a != null && !a.isBlank()) {
                return a.trim();
            }
            if (b != null && !b.isBlank()) {
                return b.trim();
            }
            return null;
        }
    }
}
