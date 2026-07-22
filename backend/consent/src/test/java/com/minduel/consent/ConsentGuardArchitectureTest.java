package com.minduel.consent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.consent.application.ConsentGuard;
import com.minduel.consent.application.LiveEntryConsentGate;
import com.minduel.consent.application.RequiresConsent;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Architecture contract: required live entry points are declared on {@link LiveEntryConsentGate}
 * and must call {@link ConsentGuard} (via {@link RequiresConsent}).
 */
final class ConsentGuardArchitectureTest {

    @Test
    void liveEntryGateDeclaresAllRequiredOperations() {
        Set<ConsentGuard.Operation> annotated = new HashSet<>();
        for (Method method : LiveEntryConsentGate.class.getDeclaredMethods()) {
            if (!Modifier.isPublic(method.getModifiers()) || method.isSynthetic()) {
                continue;
            }
            RequiresConsent requires = method.getAnnotation(RequiresConsent.class);
            assertNotNull(requires, method.getName() + " must be annotated with @RequiresConsent");
            annotated.add(requires.value());
            assertEquals(1, method.getParameterCount());
            assertEquals(UUID.class, method.getParameterTypes()[0]);
        }
        assertEquals(
                EnumSet.allOf(ConsentGuard.Operation.class),
                EnumSet.copyOf(annotated),
                "LiveEntryConsentGate must cover every ConsentGuard.Operation");
    }

    @Test
    void consentGuardMethodsAreAnnotatedAndLiveOperationsIncludeQueuesAndMedia() throws Exception {
        assertAnnotated(ConsentGuard.class, "requireRandomQueue", ConsentGuard.Operation.RANDOM_QUEUE);
        assertAnnotated(
                ConsentGuard.class, "requireCompetitionQueue", ConsentGuard.Operation.COMPETITION_QUEUE);
        assertAnnotated(ConsentGuard.class, "requireMediaGrant", ConsentGuard.Operation.MEDIA_GRANT);
        assertAnnotated(
                ConsentGuard.class, "requireAssessmentCompletion", ConsentGuard.Operation.ASSESSMENT_COMPLETION);
        assertAnnotated(
                ConsentGuard.class, "requireOptionalAnalytics", ConsentGuard.Operation.OPTIONAL_ANALYTICS);

        assertAnnotated(
                LiveEntryConsentGate.class, "beforeRandomQueueJoin", ConsentGuard.Operation.RANDOM_QUEUE);
        assertAnnotated(
                LiveEntryConsentGate.class,
                "beforeCompetitionQueueJoin",
                ConsentGuard.Operation.COMPETITION_QUEUE);
        assertAnnotated(LiveEntryConsentGate.class, "beforeMediaGrant", ConsentGuard.Operation.MEDIA_GRANT);
    }

    @Test
    void liveEntryGateDependsOnConsentGuardOnlyForEnforcement() {
        assertEquals(1, LiveEntryConsentGate.class.getDeclaredConstructors().length);
        Class<?>[] params = LiveEntryConsentGate.class.getDeclaredConstructors()[0].getParameterTypes();
        assertEquals(1, params.length);
        assertEquals(ConsentGuard.class, params[0]);
        assertTrue(Arrays.stream(LiveEntryConsentGate.class.getDeclaredFields())
                .anyMatch(f -> f.getType().equals(ConsentGuard.class)));
    }

    @Test
    void documentedCallSitesMatchGuardOperations() {
        assertEquals(
                EnumSet.allOf(ConsentGuard.Operation.class),
                EnumSet.copyOf(Arrays.asList(ConsentGuard.documentedCallSites())));
    }

    private static void assertAnnotated(Class<?> type, String methodName, ConsentGuard.Operation operation)
            throws Exception {
        Method method = type.getMethod(methodName, UUID.class);
        RequiresConsent annotation = method.getAnnotation(RequiresConsent.class);
        assertNotNull(annotation, methodName);
        assertEquals(operation, annotation.value());
    }
}
