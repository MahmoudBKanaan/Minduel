package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

final class ConversationCompatibilityTest {

    @Test
    void evaluatesTurnTakingDirectnessDebateListeningIntensityAndDepth() {
        List<Integer> dims = ConversationCompatibility.conversationDimensions();
        assertEquals(List.of(6, 7, 8, 11, 31, 32), dims);
        assertTrue(ConversationCompatibility.isConversationDimension(6));
        assertTrue(ConversationCompatibility.isConversationDimension(7));
        assertTrue(ConversationCompatibility.isConversationDimension(8));
        assertTrue(ConversationCompatibility.isConversationDimension(11));
        assertTrue(ConversationCompatibility.isConversationDimension(31));
        assertTrue(ConversationCompatibility.isConversationDimension(32));
        assertFalse(ConversationCompatibility.isConversationDimension(1));
        assertFalse(ConversationCompatibility.isConversationDimension(23));
    }

    @Test
    void identicalConversationPreferencesYieldUnitCompatibility() {
        BigDecimal[] a = zeros();
        BigDecimal[] b = zeros();
        for (int dim : ConversationCompatibility.CONVERSATION_DIMENSIONS) {
            a[dim - 1] = bd("0.5");
            b[dim - 1] = bd("0.5");
        }
        // Differ on non-conversation dimensions including interests/values.
        a[0] = BigDecimal.ONE;
        b[0] = BigDecimal.ONE.negate();
        a[22] = BigDecimal.ONE; // interest dim 23
        b[22] = BigDecimal.ONE.negate();
        assertEquals(0, ConversationCompatibility.compute(a, b).compareTo(bd("1.000000")));
    }

    @Test
    void oppositeConversationPreferencesYieldZeroCompatibility() {
        BigDecimal[] a = zeros();
        BigDecimal[] b = zeros();
        for (int dim : ConversationCompatibility.CONVERSATION_DIMENSIONS) {
            a[dim - 1] = BigDecimal.ONE;
            b[dim - 1] = BigDecimal.ONE.negate();
        }
        assertEquals(0, ConversationCompatibility.compute(a, b).compareTo(bd("0.000000")));
    }

    @Test
    void partialAgreementAveragesAcrossSixDimensions() {
        BigDecimal[] a = zeros();
        BigDecimal[] b = zeros();
        // Three dimensions identical (contrib 1), three opposite (contrib 0) → average 0.5
        int[] dims = {6, 7, 8, 11, 31, 32};
        for (int i = 0; i < dims.length; i++) {
            a[dims[i] - 1] = BigDecimal.ONE;
            b[dims[i] - 1] = i < 3 ? BigDecimal.ONE : BigDecimal.ONE.negate();
        }
        assertEquals(0, ConversationCompatibility.compute(a, b).compareTo(bd("0.500000")));
    }

    @Test
    void doesNotUseProtectedAttributeDimensions() {
        // API only accepts affinity vectors — no nationality/ethnicity/location parameters.
        assertTrue(
                java.util.Arrays.stream(ConversationCompatibility.class.getMethods())
                        .filter(m -> m.getDeclaringClass() == ConversationCompatibility.class)
                        .noneMatch(m -> {
                            String n = m.getName().toLowerCase();
                            return n.contains("national")
                                    || n.contains("ethnic")
                                    || n.contains("location")
                                    || n.contains("race");
                        }));
        // Interest family is excluded from conversation component.
        assertFalse(ConversationCompatibility.isConversationDimension(23));
        assertFalse(ConversationCompatibility.isConversationDimension(30));
        // Values/topic axes (17–22) are also outside this component.
        assertFalse(ConversationCompatibility.isConversationDimension(17));
        assertFalse(ConversationCompatibility.isConversationDimension(22));
    }

    @Test
    void rejectsInvalidVectors() {
        assertThrows(
                IllegalArgumentException.class,
                () -> ConversationCompatibility.compute(new BigDecimal[] {BigDecimal.ONE}, zeros()));
    }

    private static BigDecimal[] zeros() {
        BigDecimal[] v = new BigDecimal[32];
        Arrays.fill(v, BigDecimal.ZERO);
        return v;
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(6, RoundingMode.HALF_EVEN);
    }
}
