package com.minduel.assessment.infrastructure.importer;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Item;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Localisation;
import com.minduel.assessment.infrastructure.importer.AssessmentPackValidator.AssessmentPackValidationException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Infrastructure-level smoke coverage; primary suite is {@link com.minduel.assessment.AssessmentPackValidatorTest}. */
final class AssessmentPackValidatorTest {

    @Test
    void acceptsValidPack() {
        AssessmentPackValidator.validate(validPack());
    }

    @Test
    void rejectsMissingDimensionsDuplicateOrdinalsInvalidWeights() {
        AssessmentPackDocument pack = validPack();
        List<Item> items = new ArrayList<>(pack.items());
        Item broken = items.get(0);
        items.set(
                0,
                new Item(
                        broken.stableKey(),
                        broken.ordinal(),
                        broken.reverseKey(),
                        broken.itemQuality(),
                        List.of(0.1, 0.2),
                        broken.localisations()));
        items.set(
                1,
                new Item(
                        items.get(1).stableKey(),
                        1,
                        false,
                        0.5,
                        zeroWeights(),
                        items.get(1).localisations()));
        AssessmentPackDocument bad = withItems(pack, items);
        List<String> errors = AssessmentPackValidator.collectErrors(bad);
        assertTrue(errors.stream().anyMatch(e -> e.contains("exactly 32")));
        assertTrue(errors.stream().anyMatch(e -> e.contains("duplicate ordinal")));
    }

    @Test
    void rejectsIncompleteLocalisationSelfApprovalAndUnsafeSensitiveItems() {
        AssessmentPackDocument base = validPack();
        List<Item> items = new ArrayList<>(base.items());
        Item first = items.get(0);
        Map<String, Localisation> incomplete = new HashMap<>(first.localisations());
        incomplete.remove("ar");
        items.set(
                0,
                new Item(
                        first.stableKey(),
                        first.ordinal(),
                        first.reverseKey(),
                        first.itemQuality(),
                        first.weights(),
                        incomplete));

        UUID same = UUID.randomUUID();
        AssessmentPackDocument selfApprove = AssessmentPackDocument.of(
                base.schemaVersion(),
                base.semanticVersion(),
                base.algorithmVersion(),
                base.contentHash(),
                same.toString(),
                same.toString(),
                base.items(),
                List.of());
        assertTrue(AssessmentPackValidator.collectErrors(selfApprove).stream()
                .anyMatch(e -> e.contains("self-approval")));

        Map<String, Localisation> sensitive = Map.of(
                "en",
                loc("This is a clinical depression screen", "Yes", "No"),
                "ar",
                loc("نص آمن", "أ", "ب"));
        items.set(
                2,
                new Item(
                        items.get(2).stableKey(),
                        items.get(2).ordinal(),
                        false,
                        0.5,
                        zeroWeights(),
                        sensitive));
        AssessmentPackDocument unsafe = withItems(base, items);
        assertThrows(AssessmentPackValidationException.class, () -> AssessmentPackValidator.validate(unsafe));
    }

    @Test
    void rejectsInvalidWeightRange() {
        AssessmentPackDocument pack = validPack();
        List<Item> items = new ArrayList<>(pack.items());
        List<Double> badWeights = new ArrayList<>(zeroWeights());
        badWeights.set(0, 1.5);
        Item first = items.get(0);
        items.set(
                0,
                new Item(
                        first.stableKey(),
                        first.ordinal(),
                        first.reverseKey(),
                        first.itemQuality(),
                        badWeights,
                        first.localisations()));
        assertTrue(AssessmentPackValidator.collectErrors(withItems(pack, items)).stream()
                .anyMatch(e -> e.contains("[-1, 1]")));
    }

    static AssessmentPackDocument validPack() {
        List<Item> items = new ArrayList<>(100);
        for (int i = 1; i <= 100; i++) {
            Map<String, Localisation> locs = Map.of(
                    "en",
                    loc("Safe wording " + i, "Option A", "Option B"),
                    "ar",
                    loc("نص " + i, "خيار أ", "خيار ب"));
            items.add(new Item("item." + i, i, false, 0.85, zeroWeights(), locs));
        }
        AssessmentPackDocument draft = AssessmentPackDocument.of(
                "1.0",
                "1.0.0",
                "affinity-v1",
                "c".repeat(64),
                UUID.randomUUID().toString(),
                UUID.randomUUID().toString(),
                items,
                List.of());
        String hash = AssessmentPackValidator.computeCanonicalContentHash(draft);
        return new AssessmentPackDocument(
                draft.schemaVersion(),
                draft.assessmentId(),
                draft.semanticVersion(),
                draft.algorithmVersion(),
                draft.lifecycle(),
                false,
                hash,
                draft.authorId(),
                draft.reviewerId(),
                null,
                draft.items(),
                draft.consistencyPairs());
    }

    static Localisation loc(String wording, String a, String b) {
        return new Localisation(wording, a, b, AssessmentPackImporter.sha256Hex(wording));
    }

    static List<Double> zeroWeights() {
        List<Double> w = new ArrayList<>(32);
        for (int i = 0; i < 32; i++) {
            w.add(0.0);
        }
        return w;
    }

    private static AssessmentPackDocument withItems(AssessmentPackDocument base, List<Item> items) {
        AssessmentPackDocument draft = new AssessmentPackDocument(
                base.schemaVersion(),
                base.assessmentId(),
                base.semanticVersion(),
                base.algorithmVersion(),
                base.lifecycle(),
                false,
                "c".repeat(64),
                base.authorId(),
                base.reviewerId(),
                null,
                items,
                base.consistencyPairs());
        String hash = AssessmentPackValidator.computeCanonicalContentHash(draft);
        return new AssessmentPackDocument(
                draft.schemaVersion(),
                draft.assessmentId(),
                draft.semanticVersion(),
                draft.algorithmVersion(),
                draft.lifecycle(),
                false,
                hash,
                draft.authorId(),
                draft.reviewerId(),
                null,
                items,
                draft.consistencyPairs());
    }
}
