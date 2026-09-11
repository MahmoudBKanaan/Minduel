package com.minduel.assessment.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.assessment.domain.*;
import com.minduel.assessment.application.port.AssessmentCompletionEventPort;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class IncrementalAssessmentWorkflowTest {
    final UUID owner = UUID.randomUUID();
    final UUID versionId = UUID.randomUUID();
    final Instant now = Instant.parse("2026-09-11T12:00:00Z");
    final Clock clock = Clock.fixed(now, ZoneOffset.UTC);
    final ActorContext actor = new ActorContext(UUID.randomUUID(), Optional.of(owner), "127.0.0.1");
    final AssessmentVersionRepository versions = mock(AssessmentVersionRepository.class);
    final AssessmentItemRepository items = mock(AssessmentItemRepository.class);
    final AssessmentItemLocalisationRepository localisations = mock(AssessmentItemLocalisationRepository.class);
    final AssessmentProgressRepository progress = mock(AssessmentProgressRepository.class);
    final AssessmentResponseRepository responses = mock(AssessmentResponseRepository.class);
    final ItemWeightRepository weights = mock(ItemWeightRepository.class);
    final ConsistencyPairRepository pairs = mock(ConsistencyPairRepository.class);
    final AffinityVectorRepository vectors = mock(AffinityVectorRepository.class);
    final AssessmentCompletionEventPort events = mock(AssessmentCompletionEventPort.class);
    final List<AssessmentItem> catalogue = new ArrayList<>();
    final Map<UUID, AssessmentResponse> saved = new LinkedHashMap<>();
    final AtomicReference<AssessmentProgress> state = new AtomicReference<>();
    final AtomicReference<AffinityVector> vector = new AtomicReference<>();
    final AtomicInteger games = new AtomicInteger();

    SaveAssessmentResponseUseCase saver() {
        return new SaveAssessmentResponseUseCase(versions, items, progress, responses, clock);
    }
    GetCurrentAssessmentUseCase reader() {
        return new GetCurrentAssessmentUseCase(versions, items, localisations, progress, responses, clock);
    }
    CompleteAssessmentUseCase completer() {
        return new CompleteAssessmentUseCase(versions, items, progress, responses, pairs, weights,
                vectors, new AssessmentQualityService(), events, clock);
    }
    GetAssessmentResult current() {
        return reader().get(new GetAssessmentQuery(GetAssessmentQuery.Language.en), actor);
    }
    SaveAssessmentResponseCommand command(int index, int answer, String key) {
        return new SaveAssessmentResponseCommand(catalogue.get(index).id(), versionId, answer,
                state.get() == null ? 1 : state.get().serverRevision() + 1, key);
    }

    @BeforeEach
    void setup() throws Exception {
        var version = new AssessmentVersion(versionId, "acp2-owner-0.2", "ACTIVE", 128,
                "acp2-mean-v1", "f".repeat(64), null, now, now);
        when(versions.findActive()).thenReturn(List.of(version));
        when(versions.findById(versionId)).thenReturn(Optional.of(version));
        var source = new ObjectMapper().readTree(getClass().getResourceAsStream("/content/acp2-owner-0.2.json"));
        for (var dim : source.get("dimensions")) {
            for (var item : dim.get("items")) {
                int ordinal = Integer.parseInt(item.get("id").asText());
                UUID id = UUID.randomUUID();
                var model = AssessmentItem.metadata(id, versionId, "acp2_" + ordinal, ordinal,
                        item.get("plusOption").asText().equals("A"), BigDecimal.ONE, "ACTIVE");
                catalogue.add(model);
                when(weights.findByItemOrdered(id)).thenReturn(List.of(
                        new ItemWeight(id, (short) dim.get("id").asInt(), BigDecimal.ONE)));
                when(localisations.findByItemAndLanguage(id, "en")).thenReturn(Optional.of(
                        new AssessmentItemLocalisation(UUID.randomUUID(), id, "en", item.get("stem").asText(),
                                item.get("optionA").asText(), item.get("optionB").asText(), "f".repeat(64), null)));
            }
        }
        when(items.findByVersionOrdered(versionId)).thenReturn(catalogue);
        when(progress.findLatest(owner, versionId)).thenAnswer(i -> Optional.ofNullable(state.get()));
        when(progress.create(any())).thenAnswer(i -> { state.set(i.getArgument(0)); return state.get(); });
        when(progress.completedGames(any())).thenAnswer(i -> games.get());
        when(progress.advance(any(), eq(owner), anyLong(), anyLong(), anyInt(), any())).thenAnswer(i -> {
            state.set(state.get().advance(i.getArgument(2), i.getArgument(3), i.getArgument(4), i.getArgument(5)));
            return true;
        });
        when(progress.complete(any(), eq(owner), anyLong(), anyLong(), any())).thenAnswer(i -> {
            state.set(state.get().complete(i.getArgument(2), i.getArgument(3), i.getArgument(4))); return true;
        });
        when(responses.findByProgress(any())).thenAnswer(i -> List.copyOf(saved.values()));
        when(responses.countByProgress(any())).thenAnswer(i -> saved.size());
        when(responses.findByProgressAndItem(any(), any())).thenAnswer(i -> Optional.ofNullable(saved.get(i.getArgument(1))));
        when(responses.findByProgressAndClientCommand(any(), any())).thenAnswer(i -> saved.values().stream()
                .filter(v -> v.clientCommandId().equals(i.getArgument(1))).findFirst());
        when(responses.create(any())).thenAnswer(i -> { AssessmentResponse r = i.getArgument(0); saved.put(r.itemId(), r); return r; });
        when(pairs.findByVersion(versionId)).thenReturn(List.of());
        when(vectors.findCurrentByAccount(owner)).thenAnswer(i -> Optional.ofNullable(vector.get()));
        when(vectors.create(any())).thenAnswer(i -> { vector.set(i.getArgument(0)); return vector.get(); });
    }

    @Test
    void sixteenSectionsSurviveServiceRestartsAndOnlyFinalCompletionPublishesAffinity() {
        assertFalse(current().progress().gameReady());
        for (int section = 0; section < 16; section++) {
            var before = current();
            assertEquals(section * 8 + 1, before.progress().nextOrder());
            assertEquals(section * 8 + 1, before.progress().batchStartOrder());
            assertFalse(before.progress().complete());
            for (int index = section * 8; index < (section + 1) * 8; index++) {
                var item = catalogue.get(index);
                int positive = item.reverseKey() ? -1 : 1;
                var cmd = command(index, positive, UUID.randomUUID().toString());
                var result = saver().save(cmd, actor);
                // Fresh service simulates backend restart; retry uses durable command identity.
                assertEquals(result, saver().save(cmd, actor));
                assertEquals(index + 1, saved.size());
                assertEquals(index + 1, current().progress().serverRevision());
                assertEquals(positive, current().items().get(index % 8).savedAnswer());
            }
            assertTrue(current().progress().gameReady());
            assertNull(current().progress().nextOrder());
            assertNull(vector.get());
            if (section < 15) {
                int next = (section + 1) * 8;
                assertThrows(ObjectForbiddenException.class, () -> saver().save(command(next, 1, UUID.randomUUID().toString()), actor));
                assertThrows(StateConflictException.class, () -> completer().complete(
                        CompleteAssessmentCommand.of(versionId, state.get().serverRevision(), UUID.randomUUID().toString()), actor));
                // Queue cancellations and reads do not increment completed games.
                assertEquals(next, current().progress().answeredItems());
                games.incrementAndGet();
            }
        }
        var cmd = CompleteAssessmentCommand.of(versionId, 128, UUID.randomUUID().toString());
        var complete = completer().complete(cmd, actor);
        assertTrue(complete.matchingEligible());
        assertEquals(32, vector.get().values().length);
        for (float value : vector.get().values()) assertEquals(1f, value, 0.000001);
        assertEquals(complete, completer().complete(cmd, actor));
        verify(events, times(1)).publish(any());
        assertTrue(current().progress().complete());
        // Purging raw answers after final computation must never restart onboarding.
        saved.clear();
        assertEquals(128, current().progress().answeredItems());
        assertTrue(current().progress().gameReady());
        var summary = new AffinitySummaryService().summarize(vector.get().id(),
                AffinityVector32.zeros(), AffinityConfidence32.zeros(), GetAffinitySummaryQuery.Language.en, true);
        assertEquals(32, summary.sections().size());
        assertEquals("Social energy", summary.sections().getFirst().title());
    }

    @Test
    void rejectsSkippingStaleRevisionsAndReusingCommandForDifferentAnswer() {
        current();
        assertThrows(StateConflictException.class, () -> saver().save(command(1, 1, UUID.randomUUID().toString()), actor));
        var first = command(0, -1, UUID.randomUUID().toString());
        saver().save(first, actor);
        assertThrows(StateConflictException.class, () -> saver().save(new SaveAssessmentResponseCommand(
                first.itemId(), versionId, 1, first.clientRevision(), first.idempotencyKey()), actor));
        assertThrows(StateConflictException.class, () -> saver().save(new SaveAssessmentResponseCommand(
                catalogue.get(1).id(), versionId, 1, 1, UUID.randomUUID().toString()), actor));
        assertEquals(1, saved.size());
        verify(vectors, never()).create(any());
    }

    @Test
    void arabicInterfaceReturnsExactEnglishSourceWithExplicitLanguage() {
        var result = reader().get(new GetAssessmentQuery(GetAssessmentQuery.Language.ar), actor);
        assertEquals(8, result.items().size());
        assertTrue(result.items().stream().allMatch(i -> i.contentLanguage().equals("en")));
        assertEquals(2, result.items().stream().map(GetAssessmentResult.Item::dimensionId).distinct().count());
    }

    @Test
    void mixedSourceAnswersProduceIndependentFourItemMeansForAllDimensions() {
        List<AssessmentResponse> answers = new ArrayList<>();
        Map<UUID, List<ItemWeight>> weightsByItem = new HashMap<>();
        UUID progressId = UUID.randomUUID();
        for (AssessmentItem item : catalogue) {
            int dimension = (item.ordinal() - 1) / 4;
            int withinDimension = (item.ordinal() - 1) % 4;
            int signed = withinDimension < dimension % 5 ? 1 : -1;
            short wire = (short) (item.reverseKey() ? -signed : signed);
            answers.add(AssessmentResponse.capture(UUID.randomUUID(), progressId, item.id(), wire, UUID.randomUUID(), now));
            weightsByItem.put(item.id(), weights.findByItemOrdered(item.id()));
        }
        float[] values = new AssessmentQualityService().calculateVectorValues(catalogue, answers, weightsByItem);
        for (int dimension = 0; dimension < 32; dimension++) {
            assertEquals((dimension % 5) * 0.5f - 1f, values[dimension], 0.000001);
        }
    }
}
