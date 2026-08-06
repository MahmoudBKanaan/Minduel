package com.minduel.assessment.infrastructure.importer;

import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Approval;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.ConsistencyPair;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Item;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Localisation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates a controlled assessment pack before import (KB affinity model governance). Rejects
 * missing dimensions, duplicate ordinals, invalid weights, incomplete localisation, self-approval
 * and unsafe sensitive items. Candidate content may only be {@code DRAFT} or {@code PILOT}.
 */
public final class AssessmentPackValidator {
    public static final String SUPPORTED_SCHEMA = "1.0";
    public static final int REQUIRED_ITEMS = 100;
    public static final int REQUIRED_DIMENSIONS = 32;

    private static final Set<String> ALLOWED_PACK_LIFECYCLES = Set.of("DRAFT", "PILOT");
    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");
    private static final Pattern UUID_LIKE =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    /** Clinical / diagnostic / high-risk wording cues that must not appear in V1 items. */
    private static final List<String> UNSAFE_SENSITIVE_MARKERS = List.of(
            "diagnos",
            "disorder",
            "psychiatr",
            "clinical depression",
            "suicide",
            "self-harm",
            "iq test",
            "intelligence quotient",
            "employability",
            "credit score",
            "prescribe",
            "medication for");

    private AssessmentPackValidator() {}

    public static void validate(AssessmentPackDocument pack) {
        Objects.requireNonNull(pack, "pack");
        List<String> errors = collectErrors(pack);
        if (!errors.isEmpty()) {
            throw new AssessmentPackValidationException(errors);
        }
    }

    public static List<String> collectErrors(AssessmentPackDocument pack) {
        List<String> errors = new ArrayList<>();
        if (pack == null) {
            errors.add("pack is required");
            return errors;
        }
        if (!SUPPORTED_SCHEMA.equals(pack.schemaVersion())) {
            errors.add("unsupported schemaVersion: " + pack.schemaVersion());
        }
        requireNonBlank(pack.semanticVersion(), "semanticVersion", errors);
        requireNonBlank(pack.algorithmVersion(), "algorithmVersion", errors);

        String lifecycle =
                pack.lifecycle() == null ? "DRAFT" : pack.lifecycle().strip().toUpperCase(Locale.ROOT);
        if (!ALLOWED_PACK_LIFECYCLES.contains(lifecycle)) {
            errors.add("lifecycle must be DRAFT or PILOT (never production-approved): " + pack.lifecycle());
        }
        if (Boolean.TRUE.equals(pack.productionApproved())) {
            errors.add("productionApproved must be false for controlled candidate import");
        }
        Approval approval = pack.approval();
        if (approval != null
                && approval.status() != null
                && "APPROVED".equalsIgnoreCase(approval.status().strip())) {
            errors.add("approval.status APPROVED is not allowed for DRAFT/PILOT candidate packs");
        }

        if (pack.contentHash() == null
                || !SHA_256.matcher(pack.contentHash().strip().toLowerCase(Locale.ROOT))
                        .matches()) {
            errors.add("contentHash must be lowercase SHA-256");
        }
        if (pack.authorId() == null
                || !UUID_LIKE.matcher(pack.authorId().strip()).matches()) {
            errors.add("authorId must be a UUID");
        }
        if (pack.reviewerId() == null
                || !UUID_LIKE.matcher(pack.reviewerId().strip()).matches()) {
            errors.add("reviewerId must be a UUID");
        }
        if (pack.authorId() != null
                && pack.reviewerId() != null
                && pack.authorId().strip().equalsIgnoreCase(pack.reviewerId().strip())) {
            errors.add("self-approval is forbidden: authorId and reviewerId must differ");
        }
        if (pack.items() == null) {
            errors.add("pack must contain exactly 100 items");
            return errors;
        }
        if (pack.items().size() != REQUIRED_ITEMS) {
            errors.add(
                    "pack must contain exactly 100 items (found " + pack.items().size() + ")");
            return errors;
        }

        Set<Integer> ordinals = new HashSet<>();
        Set<String> stableKeys = new HashSet<>();
        for (int i = 0; i < pack.items().size(); i++) {
            Item item = pack.items().get(i);
            String prefix = "items[" + i + "]";
            if (item == null) {
                errors.add(prefix + " is null");
                continue;
            }
            if (item.stableKey() == null || item.stableKey().isBlank()) {
                errors.add(prefix + ".stableKey is required");
            } else if (!stableKeys.add(item.stableKey().strip())) {
                errors.add("duplicate stableKey: " + item.stableKey());
            }
            if (item.ordinal() < 1 || item.ordinal() > 100) {
                errors.add(prefix + ".ordinal must be between 1 and 100");
            } else if (!ordinals.add(item.ordinal())) {
                errors.add("duplicate ordinal: " + item.ordinal());
            }
            if (item.itemQuality() < 0.0 || item.itemQuality() > 1.0) {
                errors.add(prefix + ".itemQuality must be between 0 and 1");
            }
            if (item.weights() == null || item.weights().size() != REQUIRED_DIMENSIONS) {
                errors.add(prefix + ".weights must contain exactly 32 dimensions");
            } else {
                for (int d = 0; d < item.weights().size(); d++) {
                    Double w = item.weights().get(d);
                    if (w == null || w.isNaN() || w.isInfinite() || w < -1.0 || w > 1.0) {
                        errors.add(prefix + ".weights[" + d + "] must be a finite value in [-1, 1]");
                    }
                }
            }
            if (item.localisations() == null
                    || !item.localisations().containsKey("en")
                    || !item.localisations().containsKey("ar")) {
                errors.add(prefix + " requires en and ar localisations");
            } else {
                validateLocalisation(
                        prefix + ".localisations.en", item.localisations().get("en"), errors);
                validateLocalisation(
                        prefix + ".localisations.ar", item.localisations().get("ar"), errors);
                rejectUnsafeSensitive(prefix, item.localisations().get("en"), errors);
                rejectUnsafeSensitive(prefix, item.localisations().get("ar"), errors);
            }
        }
        if (ordinals.size() == REQUIRED_ITEMS) {
            for (int o = 1; o <= REQUIRED_ITEMS; o++) {
                if (!ordinals.contains(o)) {
                    errors.add("missing ordinal: " + o);
                }
            }
        }
        if (pack.consistencyPairs() != null) {
            for (int i = 0; i < pack.consistencyPairs().size(); i++) {
                ConsistencyPair pair = pack.consistencyPairs().get(i);
                String prefix = "consistencyPairs[" + i + "]";
                if (pair == null) {
                    errors.add(prefix + " is null");
                    continue;
                }
                if (pair.firstStableKey() == null
                        || pair.secondStableKey() == null
                        || pair.firstStableKey().equals(pair.secondStableKey())) {
                    errors.add(prefix + " requires two distinct stable keys");
                }
                if (pair.relation() == null
                        || (!"SAME".equals(pair.relation()) && !"OPPOSED".equals(pair.relation()))) {
                    errors.add(prefix + ".relation must be SAME or OPPOSED");
                }
                if (pair.weight() < 0.0 || pair.weight() > 1.0) {
                    errors.add(prefix + ".weight must be between 0 and 1");
                }
            }
        }

        if (pack.contentHash() != null
                && SHA_256.matcher(pack.contentHash().strip().toLowerCase(Locale.ROOT))
                        .matches()) {
            String expected = computeCanonicalContentHash(pack);
            if (!expected.equals(pack.contentHash().strip().toLowerCase(Locale.ROOT))) {
                errors.add("contentHash mismatch");
            }
        }
        return errors;
    }

    /**
     * Deterministic pack content hash used for immutability checks (KB two-person approval / hash).
     * Matches the ACP-1 candidate generator algorithm.
     */
    public static String computeCanonicalContentHash(AssessmentPackDocument pack) {
        Objects.requireNonNull(pack, "pack");
        StringBuilder sb = new StringBuilder();
        String assessmentId =
                pack.assessmentId() == null ? "ACP-1" : pack.assessmentId().strip();
        String lifecycle =
                pack.lifecycle() == null ? "DRAFT" : pack.lifecycle().strip().toUpperCase(Locale.ROOT);
        sb.append(assessmentId).append('\n');
        sb.append(nullToEmpty(pack.semanticVersion()).strip()).append('\n');
        sb.append(nullToEmpty(pack.algorithmVersion()).strip()).append('\n');
        sb.append(lifecycle).append('\n');
        sb.append(nullToEmpty(pack.authorId()).strip()).append('\n');
        sb.append(nullToEmpty(pack.reviewerId()).strip());
        if (pack.items() != null) {
            List<Item> ordered = pack.items().stream()
                    .filter(Objects::nonNull)
                    .sorted((a, b) -> Integer.compare(a.ordinal(), b.ordinal()))
                    .toList();
            for (Item item : ordered) {
                sb.append('\n');
                sb.append(nullToEmpty(item.stableKey()).strip()).append('|');
                sb.append(item.ordinal()).append('|');
                sb.append(item.reverseKey() ? 1 : 0).append('|');
                sb.append(String.format(Locale.ROOT, "%.5f", item.itemQuality()))
                        .append('|');
                if (item.weights() != null) {
                    for (int i = 0; i < item.weights().size(); i++) {
                        if (i > 0) {
                            sb.append(',');
                        }
                        Double w = item.weights().get(i);
                        Double value = w == null ? Double.valueOf(0.0d) : w;
                        sb.append(String.format(Locale.ROOT, "%.6f", value));
                    }
                }
                Localisation en = item.localisations() == null
                        ? null
                        : item.localisations().get("en");
                Localisation ar = item.localisations() == null
                        ? null
                        : item.localisations().get("ar");
                sb.append("|en:")
                        .append(en == null ? "" : nullToEmpty(en.wording()))
                        .append('|')
                        .append(en == null ? "" : nullToEmpty(en.optionA()))
                        .append('|')
                        .append(en == null ? "" : nullToEmpty(en.optionB()));
                sb.append("|ar:")
                        .append(ar == null ? "" : nullToEmpty(ar.wording()))
                        .append('|')
                        .append(ar == null ? "" : nullToEmpty(ar.optionA()))
                        .append('|')
                        .append(ar == null ? "" : nullToEmpty(ar.optionB()));
            }
        }
        if (pack.consistencyPairs() != null) {
            for (ConsistencyPair pair : pack.consistencyPairs()) {
                if (pair == null) {
                    continue;
                }
                sb.append('\n')
                        .append(nullToEmpty(pair.firstStableKey()).strip())
                        .append('|')
                        .append(nullToEmpty(pair.secondStableKey()).strip())
                        .append('|')
                        .append(nullToEmpty(pair.relation()).strip())
                        .append('|')
                        .append(String.format(Locale.ROOT, "%.5f", pair.weight()));
            }
        }
        return AssessmentPackImporter.sha256Hex(sb.toString());
    }

    private static void validateLocalisation(String prefix, Localisation loc, List<String> errors) {
        if (loc == null) {
            errors.add(prefix + " is required");
            return;
        }
        if (loc.wording() == null || loc.wording().isBlank()) {
            errors.add(prefix + ".wording is required");
        }
        if (loc.optionA() == null || loc.optionA().isBlank()) {
            errors.add(prefix + ".optionA is required");
        }
        if (loc.optionB() == null || loc.optionB().isBlank()) {
            errors.add(prefix + ".optionB is required");
        }
        if (loc.wordingHash() == null
                || !SHA_256.matcher(loc.wordingHash().strip().toLowerCase(Locale.ROOT))
                        .matches()) {
            errors.add(prefix + ".wordingHash must be lowercase SHA-256");
        } else if (loc.wording() != null && !loc.wording().isBlank()) {
            String expected = AssessmentPackImporter.sha256Hex(loc.wording());
            if (!expected.equals(loc.wordingHash().strip().toLowerCase(Locale.ROOT))) {
                errors.add(prefix + ".wordingHash mismatch");
            }
        }
    }

    private static void rejectUnsafeSensitive(String prefix, Localisation loc, List<String> errors) {
        if (loc == null) {
            return;
        }
        String blob = (nullToEmpty(loc.wording()) + " " + nullToEmpty(loc.optionA()) + " " + nullToEmpty(loc.optionB()))
                .toLowerCase(Locale.ROOT);
        for (String marker : UNSAFE_SENSITIVE_MARKERS) {
            if (blob.contains(marker)) {
                errors.add(prefix + " contains unsafe sensitive content marker: " + marker);
                return;
            }
        }
    }

    private static void requireNonBlank(String value, String name, List<String> errors) {
        if (value == null || value.isBlank()) {
            errors.add(name + " is required");
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public static final class AssessmentPackValidationException extends IllegalArgumentException {
        private final List<String> errors;

        public AssessmentPackValidationException(List<String> errors) {
            super("assessment pack validation failed: " + String.join("; ", errors));
            this.errors = List.copyOf(errors);
        }

        public List<String> errors() {
            return errors;
        }
    }
}
