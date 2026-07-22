package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.domain.VectorCalculationInput.OrderedResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class VectorCalculationInputTest {
    private static final Instant NOW = Instant.parse("2026-07-28T16:00:00Z");

    @Test
    void containsOrderedResponsesWeightsQualitiesAndConsistencyPairsForOneVersion() {
        UUID versionId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        UUID item3 = UUID.randomUUID();

        List<OrderedResponse> responses = List.of(
                OrderedResponse.of(item1, 1, AssessmentResponse.ANSWER_POSITIVE),
                OrderedResponse.of(item2, 2, AssessmentResponse.ANSWER_NEGATIVE),
                OrderedResponse.of(item3, 3, AssessmentResponse.ANSWER_POSITIVE));

        Map<UUID, List<ItemWeight>> weights = new LinkedHashMap<>();
        weights.put(item1, List.of(new ItemWeight(item1, (short) 1, new BigDecimal("0.5"))));
        weights.put(item2, List.of(new ItemWeight(item2, (short) 2, new BigDecimal("-0.25"))));
        weights.put(item3, fullWeights(item3));

        Map<UUID, BigDecimal> qualities = Map.of(
                item1, new BigDecimal("0.80"),
                item2, new BigDecimal("0.90"),
                item3, BigDecimal.ONE);

        ConsistencyPair pair = new ConsistencyPair(
                UUID.randomUUID(),
                versionId,
                item1,
                item2,
                "SAME",
                new BigDecimal("0.75"));

        VectorCalculationInput input =
                VectorCalculationInput.of(versionId, responses, weights, qualities, List.of(pair));

        assertEquals(versionId, input.assessmentVersionId());
        assertEquals(3, input.responseCount());
        assertEquals(1, input.orderedResponses().getFirst().ordinal());
        assertEquals(3, input.orderedResponses().get(2).ordinal());
        assertEquals(1, input.weightsFor(item1).size());
        assertEquals(32, input.weightsFor(item3).size());
        assertEquals(0, new BigDecimal("0.80").compareTo(input.qualityFor(item1)));
        assertEquals(1, input.consistencyPairs().size());
        assertEquals("SAME", input.consistencyPairs().getFirst().relation());
    }

    @Test
    void buildsOrderedResponseFromAssessmentResponse() {
        UUID itemId = UUID.randomUUID();
        AssessmentResponse response = AssessmentResponse.capture(
                UUID.randomUUID(),
                UUID.randomUUID(),
                itemId,
                AssessmentResponse.ANSWER_NEGATIVE,
                UUID.randomUUID(),
                NOW);
        OrderedResponse ordered = OrderedResponse.from(response, 7);
        assertEquals(itemId, ordered.itemId());
        assertEquals(7, ordered.ordinal());
        assertEquals(AssessmentResponse.ANSWER_NEGATIVE, ordered.answer());
    }

    @Test
    void rejectsEmptyOrUnorderedResponses() {
        UUID versionId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> weights =
                Map.of(item1, List.of(new ItemWeight(item1, (short) 1, BigDecimal.ONE)));
        Map<UUID, BigDecimal> qualities = Map.of(item1, BigDecimal.ONE);

        assertThrows(
                IllegalArgumentException.class,
                () -> VectorCalculationInput.of(versionId, List.of(), weights, qualities, List.of()));

        UUID item2 = UUID.randomUUID();
        Map<UUID, List<ItemWeight>> twoWeights = new HashMap<>(weights);
        twoWeights.put(item2, List.of(new ItemWeight(item2, (short) 1, BigDecimal.ONE)));
        Map<UUID, BigDecimal> twoQualities = new HashMap<>(qualities);
        twoQualities.put(item2, BigDecimal.ONE);
        List<OrderedResponse> descending = List.of(
                OrderedResponse.of(item2, 2, AssessmentResponse.ANSWER_POSITIVE),
                OrderedResponse.of(item1, 1, AssessmentResponse.ANSWER_POSITIVE));
        assertThrows(
                IllegalArgumentException.class,
                () -> VectorCalculationInput.of(versionId, descending, twoWeights, twoQualities, List.of()));
    }

    @Test
    void rejectsMissingWeightsOrQualityForAnsweredItem() {
        UUID versionId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        List<OrderedResponse> responses =
                List.of(OrderedResponse.of(item1, 1, AssessmentResponse.ANSWER_POSITIVE));

        assertThrows(
                IllegalArgumentException.class,
                () -> VectorCalculationInput.of(
                        versionId, responses, Map.of(), Map.of(item1, BigDecimal.ONE), List.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> VectorCalculationInput.of(
                        versionId,
                        responses,
                        Map.of(item1, List.of(new ItemWeight(item1, (short) 1, BigDecimal.ONE))),
                        Map.of(),
                        List.of()));
    }

    @Test
    void rejectsConsistencyPairFromAnotherVersion() {
        UUID versionId = UUID.randomUUID();
        UUID otherVersion = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID item2 = UUID.randomUUID();
        List<OrderedResponse> responses = List.of(
                OrderedResponse.of(item1, 1, AssessmentResponse.ANSWER_POSITIVE),
                OrderedResponse.of(item2, 2, AssessmentResponse.ANSWER_NEGATIVE));
        Map<UUID, List<ItemWeight>> weights = Map.of(
                item1, List.of(new ItemWeight(item1, (short) 1, BigDecimal.ONE)),
                item2, List.of(new ItemWeight(item2, (short) 2, BigDecimal.ONE.negate())));
        Map<UUID, BigDecimal> qualities = Map.of(item1, BigDecimal.ONE, item2, BigDecimal.ONE);
        ConsistencyPair foreign = new ConsistencyPair(
                UUID.randomUUID(), otherVersion, item1, item2, "OPPOSED", new BigDecimal("0.5"));

        assertThrows(
                IllegalArgumentException.class,
                () -> VectorCalculationInput.of(versionId, responses, weights, qualities, List.of(foreign)));
    }

    @Test
    void rejectsInvalidQualityCoefficientAndWeightItemMismatch() {
        UUID versionId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        UUID otherItem = UUID.randomUUID();
        List<OrderedResponse> responses =
                List.of(OrderedResponse.of(item1, 1, AssessmentResponse.ANSWER_POSITIVE));

        assertThrows(
                IllegalArgumentException.class,
                () -> VectorCalculationInput.of(
                        versionId,
                        responses,
                        Map.of(item1, List.of(new ItemWeight(item1, (short) 1, BigDecimal.ONE))),
                        Map.of(item1, new BigDecimal("1.5")),
                        List.of()));

        assertThrows(
                IllegalArgumentException.class,
                () -> VectorCalculationInput.of(
                        versionId,
                        responses,
                        Map.of(item1, List.of(new ItemWeight(otherItem, (short) 1, BigDecimal.ONE))),
                        Map.of(item1, BigDecimal.ONE),
                        List.of()));
    }

    @Test
    void orderedResponseValidatesOrdinalAndAnswer() {
        UUID itemId = UUID.randomUUID();
        assertThrows(
                IllegalArgumentException.class,
                () -> OrderedResponse.of(itemId, 0, AssessmentResponse.ANSWER_POSITIVE));
        assertThrows(
                IllegalArgumentException.class,
                () -> OrderedResponse.of(itemId, 101, AssessmentResponse.ANSWER_POSITIVE));
        assertThrows(IllegalArgumentException.class, () -> OrderedResponse.of(itemId, 1, (short) 0));
    }

    @Test
    void returnedCollectionsAreUnmodifiable() {
        UUID versionId = UUID.randomUUID();
        UUID item1 = UUID.randomUUID();
        VectorCalculationInput input = VectorCalculationInput.of(
                versionId,
                List.of(OrderedResponse.of(item1, 1, AssessmentResponse.ANSWER_POSITIVE)),
                Map.of(item1, List.of(new ItemWeight(item1, (short) 1, BigDecimal.ONE))),
                Map.of(item1, BigDecimal.ONE),
                List.of());
        assertThrows(UnsupportedOperationException.class, () -> input.orderedResponses().add(null));
        assertThrows(UnsupportedOperationException.class, () -> input.consistencyPairs().add(null));
        assertThrows(UnsupportedOperationException.class, () -> input.qualityByItemId().put(UUID.randomUUID(), BigDecimal.ZERO));
        assertTrue(input.weightsByItemId().containsKey(item1));
    }

    private static List<ItemWeight> fullWeights(UUID itemId) {
        List<ItemWeight> rows = new ArrayList<>(32);
        for (short d = 1; d <= 32; d++) {
            rows.add(new ItemWeight(itemId, d, BigDecimal.ZERO));
        }
        return rows;
    }
}
