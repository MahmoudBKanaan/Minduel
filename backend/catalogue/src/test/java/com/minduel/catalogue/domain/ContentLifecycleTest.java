package com.minduel.catalogue.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

final class ContentLifecycleTest {

    @Test
    void definesKbStates() {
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
    @MethodSource("transitionMatrix")
    void enforcesExplicitTransitionMatrix(
            ContentLifecycle from, ContentLifecycle to, boolean allowed) {
        assertEquals(allowed, from.canTransitionTo(to));
        if (!allowed) {
            assertThrows(IllegalStateException.class, () -> from.requireTransition(to));
        } else {
            from.requireTransition(to);
        }
    }

    static Stream<Arguments> transitionMatrix() {
        return Stream.of(
                Arguments.of(ContentLifecycle.DRAFT, ContentLifecycle.IN_REVIEW, true),
                Arguments.of(ContentLifecycle.DRAFT, ContentLifecycle.RETIRED, true),
                Arguments.of(ContentLifecycle.DRAFT, ContentLifecycle.ACTIVE, false),
                Arguments.of(ContentLifecycle.DRAFT, ContentLifecycle.APPROVED, false),
                Arguments.of(ContentLifecycle.IN_REVIEW, ContentLifecycle.APPROVED, true),
                Arguments.of(ContentLifecycle.IN_REVIEW, ContentLifecycle.DRAFT, true),
                Arguments.of(ContentLifecycle.IN_REVIEW, ContentLifecycle.RETIRED, true),
                Arguments.of(ContentLifecycle.IN_REVIEW, ContentLifecycle.ACTIVE, false),
                Arguments.of(ContentLifecycle.APPROVED, ContentLifecycle.ACTIVE, true),
                Arguments.of(ContentLifecycle.APPROVED, ContentLifecycle.IN_REVIEW, true),
                Arguments.of(ContentLifecycle.APPROVED, ContentLifecycle.RETIRED, true),
                Arguments.of(ContentLifecycle.APPROVED, ContentLifecycle.DRAFT, false),
                Arguments.of(ContentLifecycle.ACTIVE, ContentLifecycle.SUSPENDED, true),
                Arguments.of(ContentLifecycle.ACTIVE, ContentLifecycle.RETIRED, true),
                Arguments.of(ContentLifecycle.ACTIVE, ContentLifecycle.DRAFT, false),
                Arguments.of(ContentLifecycle.SUSPENDED, ContentLifecycle.ACTIVE, true),
                Arguments.of(ContentLifecycle.SUSPENDED, ContentLifecycle.RETIRED, true),
                Arguments.of(ContentLifecycle.SUSPENDED, ContentLifecycle.IN_REVIEW, false),
                Arguments.of(ContentLifecycle.RETIRED, ContentLifecycle.ACTIVE, false),
                Arguments.of(ContentLifecycle.RETIRED, ContentLifecycle.DRAFT, false));
    }

    @Test
    void parseAcceptsReviewAliasAndIsServableOnlyWhenActive() {
        assertEquals(ContentLifecycle.IN_REVIEW, ContentLifecycle.parse("Review"));
        assertEquals(ContentLifecycle.IN_REVIEW, ContentLifecycle.parse("IN_REVIEW"));
        assertTrue(ContentLifecycle.ACTIVE.isServable());
        assertFalse(ContentLifecycle.SUSPENDED.isServable());
        assertTrue(ContentLifecycle.RETIRED.isTerminal());
        assertTrue(ContentLifecycle.DRAFT.allowsAuthorEdit());
        assertFalse(ContentLifecycle.ACTIVE.allowsAuthorEdit());
        assertTrue(ContentLifecycle.RETIRED.allowedTransitions().isEmpty());
    }
}
