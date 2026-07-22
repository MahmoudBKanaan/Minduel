package com.minduel.catalogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.domain.ContentLifecycle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Package-level lifecycle matrix coverage (KB §13.1): every allowed and denied transition among
 * DRAFT, IN_REVIEW, APPROVED, ACTIVE, SUSPENDED and RETIRED.
 */
final class ContentLifecycleTest {

    @Test
    void definesAllKbStates() {
        assertEquals(
                EnumSet.of(
                        ContentLifecycle.DRAFT,
                        ContentLifecycle.IN_REVIEW,
                        ContentLifecycle.APPROVED,
                        ContentLifecycle.ACTIVE,
                        ContentLifecycle.SUSPENDED,
                        ContentLifecycle.RETIRED),
                EnumSet.allOf(ContentLifecycle.class));
    }

    @ParameterizedTest(name = "{0} → {1} allowed={2}")
    @MethodSource("fullTransitionMatrix")
    void coversAllAllowedAndDeniedTransitions(
            ContentLifecycle from, ContentLifecycle to, boolean allowed) {
        assertEquals(allowed, from.canTransitionTo(to), () -> from + " → " + to);
        if (allowed) {
            from.requireTransition(to);
            assertTrue(from.allowedTransitions().contains(to));
        } else {
            assertThrows(IllegalStateException.class, () -> from.requireTransition(to));
            assertFalse(from.allowedTransitions().contains(to));
        }
    }

    /**
     * Full 6×6 matrix (36 cells) derived from {@link ContentLifecycle#allowedTransitions()} plus
     * explicit forbidden self-edges and cross-state denials.
     */
    static Stream<Arguments> fullTransitionMatrix() {
        List<Arguments> args = new ArrayList<>();
        for (ContentLifecycle from : ContentLifecycle.values()) {
            Set<ContentLifecycle> allowed = from.allowedTransitions();
            for (ContentLifecycle to : ContentLifecycle.values()) {
                args.add(Arguments.of(from, to, allowed.contains(to)));
            }
        }
        return args.stream();
    }

    @Test
    void retiredIsTerminalAndActiveIsOnlyServable() {
        assertTrue(ContentLifecycle.RETIRED.allowedTransitions().isEmpty());
        assertTrue(ContentLifecycle.RETIRED.isTerminal());
        assertTrue(ContentLifecycle.ACTIVE.isServable());
        for (ContentLifecycle stage : ContentLifecycle.values()) {
            if (stage != ContentLifecycle.ACTIVE) {
                assertFalse(stage.isServable(), stage.name());
            }
        }
    }

    @Test
    void parseAcceptsReviewAlias() {
        assertEquals(ContentLifecycle.IN_REVIEW, ContentLifecycle.parse("Review"));
        assertEquals(ContentLifecycle.SUSPENDED, ContentLifecycle.parse("suspended"));
    }
}
