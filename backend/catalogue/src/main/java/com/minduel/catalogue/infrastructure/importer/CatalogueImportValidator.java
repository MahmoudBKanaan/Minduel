package com.minduel.catalogue.infrastructure.importer;

import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.CompetitionRow;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.QuestionRow;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Structural validation for catalogue import documents (KB §13). */
public final class CatalogueImportValidator {
    public static final String SUPPORTED_SCHEMA = "1.0";
    public static final int MAX_COMPETITIONS = 200;
    public static final int MAX_QUESTIONS = 2000;
    public static final int AFFINITY_DIMENSIONS = 32;
    public static final int MIN_BATTLE_QUESTIONS_PER_LANGUAGE = 10;

    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");
    private static final Pattern UUID_LIKE =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    private CatalogueImportValidator() {}

    public static void validate(CatalogueImportDocument document) {
        List<String> errors = collectErrors(document);
        if (!errors.isEmpty()) {
            throw new CatalogueImportException(errors);
        }
    }

    public static List<String> collectErrors(CatalogueImportDocument document) {
        List<String> errors = new ArrayList<>();
        if (document == null) {
            errors.add("document is required");
            return errors;
        }
        if (!SUPPORTED_SCHEMA.equals(document.schemaVersion())) {
            errors.add("unsupported schemaVersion: " + document.schemaVersion());
        }
        validateText(document.catalogueVersionLabel(), "catalogueVersionLabel", 100, errors);
        validateMetadata(document.licenceRef(), "licenceRef", errors);
        if (document.authorId() == null
                || !UUID_LIKE.matcher(document.authorId().strip()).matches()) {
            errors.add("authorId must be a UUID");
        }
        if (document.reviewerId() == null
                || !UUID_LIKE.matcher(document.reviewerId().strip()).matches()) {
            errors.add("reviewerId must be a UUID");
        }
        if (document.authorId() != null
                && document.reviewerId() != null
                && document.authorId()
                        .strip()
                        .equalsIgnoreCase(document.reviewerId().strip())) {
            errors.add("self-approval is forbidden: authorId and reviewerId must differ");
        }

        List<CompetitionRow> competitions = document.competitions() == null ? List.of() : document.competitions();
        List<QuestionRow> questions = document.questions() == null ? List.of() : document.questions();
        if (competitions.size() > MAX_COMPETITIONS) {
            errors.add("competitions exceed row limit " + MAX_COMPETITIONS);
        }
        if (questions.size() > MAX_QUESTIONS) {
            errors.add("questions exceed row limit " + MAX_QUESTIONS);
        }
        if (competitions.isEmpty() && questions.isEmpty()) {
            errors.add("import must contain at least one competition or question row");
        }

        Set<String> competitionKeys = new HashSet<>();
        for (int i = 0; i < competitions.size(); i++) {
            CompetitionRow row = competitions.get(i);
            String prefix = "competitions[" + i + "]";
            if (row == null) {
                errors.add(prefix + " is null");
                continue;
            }
            if (row.stableKey() == null || row.stableKey().isBlank()) {
                errors.add(prefix + ".stableKey is required");
            } else if (!competitionKeys.add(row.stableKey().strip() + "\0" + row.language())) {
                errors.add("duplicate competition stableKey/language: " + row.stableKey() + "/" + row.language());
            }
            validateLanguage(prefix, row.language(), errors);
            validateText(row.stableKey(), prefix + ".stableKey", 100, errors);
            validateText(row.difficulty(), prefix + ".difficulty", 20, errors);
            if (row.durationMinutes() < 1) {
                errors.add(prefix + ".durationMinutes must be positive");
            }
            validateText(row.safetyClass(), prefix + ".safetyClass", 30, errors);
            validateText(row.title(), prefix + ".title", 200, errors);
            validateText(row.description(), prefix + ".description", 5000, errors);
            validateHash(prefix + ".contentHash", row.contentHash(), errors);
            validateVector(prefix + ".affinityVector", row.affinityVector(), false, errors);
        }

        Set<String> questionKeys = new HashSet<>();
        for (int i = 0; i < questions.size(); i++) {
            QuestionRow row = questions.get(i);
            String prefix = "questions[" + i + "]";
            if (row == null) {
                errors.add(prefix + " is null");
                continue;
            }
            if (row.stableKey() == null || row.stableKey().isBlank()) {
                errors.add(prefix + ".stableKey is required");
            } else if (!questionKeys.add(row.stableKey().strip() + "\0" + row.language())) {
                errors.add("duplicate question stableKey/language: " + row.stableKey() + "/" + row.language());
            }
            validateLanguage(prefix, row.language(), errors);
            validateText(row.stableKey(), prefix + ".stableKey", 100, errors);
            validateText(row.wording(), prefix + ".wording", 2000, errors);
            validateText(row.scoringGuidance(), prefix + ".scoringGuidance", 2000, errors);
            validateText(row.difficulty(), prefix + ".difficulty", 20, errors);
            validateText(row.safetyClass(), prefix + ".safetyClass", 30, errors);
            validateMetadata(row.sourceRef(), prefix + ".sourceRef", errors);
            validateMetadata(row.licenceRef(), prefix + ".licenceRef", errors);
            validateHash(prefix + ".contentHash", row.contentHash(), errors);
            boolean neutral = Boolean.TRUE.equals(row.neutralAffinityTarget());
            validateVector(prefix + ".affinityTarget", row.affinityTarget(), neutral, errors);
        }
        for (String language : List.of("en", "ar")) {
            long eligible = questions.stream()
                    .filter(row -> row != null && language.equals(row.language()))
                    .map(QuestionRow::stableKey)
                    .filter(java.util.Objects::nonNull)
                    .distinct()
                    .count();
            if (eligible < MIN_BATTLE_QUESTIONS_PER_LANGUAGE) {
                errors.add("language " + language + " has " + eligible
                        + " eligible unique questions; at least 10 are required for a non-repeating battle");
            }
        }
        return errors;
    }

    private static void validateLanguage(String prefix, String language, List<String> errors) {
        if (language == null || (!"en".equals(language) && !"ar".equals(language))) {
            errors.add(prefix + ".language must be en or ar");
        }
    }

    private static void validateHash(String name, String hash, List<String> errors) {
        if (hash == null
                || !SHA_256.matcher(hash.strip().toLowerCase(Locale.ROOT)).matches()) {
            errors.add(name + " must be lowercase SHA-256");
        }
    }

    private static void validateVector(
            String name, List<Double> values, boolean neutralAllowedEmpty, List<String> errors) {
        if (neutralAllowedEmpty && (values == null || values.isEmpty())) {
            return;
        }
        if (values == null || values.size() != AFFINITY_DIMENSIONS) {
            errors.add(name + " must contain exactly 32 dimensions");
            return;
        }
        for (int i = 0; i < values.size(); i++) {
            Double v = values.get(i);
            if (v == null || v.isNaN() || v.isInfinite() || v < -1.0 || v > 1.0) {
                errors.add(name + "[" + i + "] must be finite in [-1, 1]");
            }
        }
    }

    private static void requireNonBlank(String value, String name, List<String> errors) {
        if (value == null || value.isBlank()) {
            errors.add(name + " is required");
        }
    }

    private static void validateMetadata(String value, String name, List<String> errors) {
        validateText(value, name, 255, errors);
        if (value != null && (value.contains("<") || value.contains(">") || value.contains("\n"))) {
            errors.add(name + " contains unsafe metadata characters");
        }
    }

    private static void validateText(String value, String name, int maximum, List<String> errors) {
        requireNonBlank(value, name, errors);
        if (value == null) return;
        if (value.length() > maximum) errors.add(name + " exceeds " + maximum + " characters");
        if (!Normalizer.isNormalized(value, Normalizer.Form.NFC)) errors.add(name + " must use Unicode NFC");
        for (int offset = 0; offset < value.length(); ) {
            int codePoint = value.codePointAt(offset);
            if (codePoint == 0
                    || (Character.isSurrogate(value.charAt(offset)) && Character.charCount(codePoint) == 1)
                    || (Character.isISOControl(codePoint) && codePoint != '\n' && codePoint != '\t')) {
                errors.add(name + " contains invalid Unicode/control characters");
                break;
            }
            offset += Character.charCount(codePoint);
        }
    }

    public static final class CatalogueImportException extends IllegalArgumentException {
        private final List<String> errors;

        public CatalogueImportException(List<String> errors) {
            super("catalogue import validation failed: " + String.join("; ", errors));
            this.errors = List.copyOf(errors);
        }

        public List<String> errors() {
            return errors;
        }
    }
}
