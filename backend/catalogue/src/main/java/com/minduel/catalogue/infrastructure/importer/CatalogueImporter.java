package com.minduel.catalogue.infrastructure.importer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.catalogue.application.CatalogueImportPort;
import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionVector;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.CompetitionRow;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportDocument.QuestionRow;
import com.minduel.catalogue.infrastructure.importer.CatalogueImportValidator.CatalogueImportException;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Controlled catalogue importer (KB §13): validates MIME type, magic bytes, JSON/CSV schema, row
 * limits, malware scan result and licences, then materialises an atomic DRAFT import plan. Does not
 * activate content.
 */
public final class CatalogueImporter implements CatalogueImportPort {
    public static final Set<String> ALLOWED_MIME_TYPES =
            Set.of("application/json", "text/json", "text/csv", "application/csv", "text/plain");

    public static final Set<String> CLEAN_MALWARE_STATUSES = Set.of("CLEAN", "OK", "NO_THREAT", "PASSED");

    /** Matches the local edge limit so validation cannot be bypassed through buffering differences. */
    public static final int MAX_PAYLOAD_BYTES = 64 * 1024;

    private final ObjectMapper objectMapper;
    private final ImportConflictLookup conflicts;

    public CatalogueImporter(ObjectMapper objectMapper) {
        this(objectMapper, ImportConflictLookup.NONE);
    }

    public CatalogueImporter(ObjectMapper objectMapper, ImportConflictLookup conflicts) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        this.conflicts = Objects.requireNonNull(conflicts, "conflicts");
    }

    public CatalogueImporter() {
        this(new ObjectMapper().findAndRegisterModules());
    }

    @Override
    public Result validate(String contentType, byte[] payload, String malwareStatus, String licenceAcceptance) {
        ImportedCatalogue imported =
                importAtomic(new ImportRequest(contentType, payload, malwareStatus, licenceAcceptance));
        return new Result(
                imported.catalogueVersionLabel(),
                imported.competitionCount(),
                imported.questionCount(),
                imported.contentFingerprint());
    }

    public record ImportRequest(
            String declaredMimeType, byte[] payload, String malwareScanStatus, String licenceAcceptanceRef) {
        public ImportRequest {
            declaredMimeType =
                    Objects.requireNonNull(declaredMimeType, "declaredMimeType").strip();
            payload = Objects.requireNonNull(payload, "payload").clone();
            malwareScanStatus = Objects.requireNonNull(malwareScanStatus, "malwareScanStatus")
                    .strip()
                    .toUpperCase(Locale.ROOT);
            licenceAcceptanceRef = Objects.requireNonNull(licenceAcceptanceRef, "licenceAcceptanceRef")
                    .strip();
        }

        @Override
        public byte[] payload() {
            return payload.clone();
        }
    }

    public record ImportedCatalogue(
            String catalogueVersionLabel,
            String licenceRef,
            UUID authorId,
            UUID reviewerId,
            List<ImportedCompetition> competitions,
            List<ImportedQuestion> questions,
            String contentFingerprint) {
        public ImportedCatalogue {
            competitions = List.copyOf(competitions);
            questions = List.copyOf(questions);
        }

        public int competitionCount() {
            return competitions.size();
        }

        public int questionCount() {
            return questions.size();
        }
    }

    public record ImportedCompetition(
            CompetitionVersion version, CompetitionLocalisation localisation, CompetitionVector vector) {}

    public record ImportedQuestion(QuestionVersion version) {}

    /**
     * Validates the request and returns an atomic in-memory import plan (all-or-nothing). Callers
     * persist within a single transaction.
     */
    public ImportedCatalogue importAtomic(ImportRequest request) {
        Objects.requireNonNull(request, "request");
        validateMime(request.declaredMimeType());
        validatePayloadSize(request.payload());
        validateMalware(request.malwareScanStatus());
        validateLicenceAcceptance(request.licenceAcceptanceRef());
        validateUtf8(request.payload());
        detectFormatAndMagic(request.declaredMimeType(), request.payload());

        CatalogueImportDocument document = parseDocument(request.declaredMimeType(), request.payload());
        CatalogueImportValidator.validate(document);
        validateVersionConflicts(document);

        // Licence on document must be non-blank (already validated) and match acceptance context.
        if (!document.licenceRef().strip().equalsIgnoreCase(request.licenceAcceptanceRef())
                && !request.licenceAcceptanceRef()
                        .equalsIgnoreCase("ACCEPTED:" + document.licenceRef().strip())) {
            throw new CatalogueImportException(
                    List.of("licenceAcceptanceRef must accept document licenceRef " + document.licenceRef()));
        }

        return materialiseDrafts(document);
    }

    private void validateVersionConflicts(CatalogueImportDocument document) {
        List<String> errors = new ArrayList<>();
        for (CompetitionRow row :
                document.competitions() == null ? List.<CompetitionRow>of() : document.competitions()) {
            if (conflicts.conflicts(
                    "COMPETITION",
                    row.stableKey().strip(),
                    row.language(),
                    document.catalogueVersionLabel().strip(),
                    row.contentHash().strip())) {
                errors.add("competition version conflict: " + row.stableKey() + "/" + row.language());
            }
        }
        for (QuestionRow row : document.questions() == null ? List.<QuestionRow>of() : document.questions()) {
            if (conflicts.conflicts(
                    "QUESTION",
                    row.stableKey().strip(),
                    row.language(),
                    document.catalogueVersionLabel().strip(),
                    row.contentHash().strip())) {
                errors.add("question version conflict: " + row.stableKey() + "/" + row.language());
            }
        }
        if (!errors.isEmpty()) throw new CatalogueImportException(errors);
    }

    static void validateMime(String mime) {
        String normalized = mime.toLowerCase(Locale.ROOT);
        // Strip parameters e.g. application/json; charset=utf-8
        int semi = normalized.indexOf(';');
        if (semi >= 0) {
            normalized = normalized.substring(0, semi).strip();
        }
        if (!ALLOWED_MIME_TYPES.contains(normalized)) {
            throw new CatalogueImportException(List.of("MIME type not allowed: " + mime));
        }
    }

    static void validatePayloadSize(byte[] payload) {
        if (payload.length == 0) {
            throw new CatalogueImportException(List.of("payload is empty"));
        }
        if (payload.length > MAX_PAYLOAD_BYTES) {
            throw new CatalogueImportException(List.of("payload exceeds maximum size"));
        }
    }

    static void validateMalware(String status) {
        if (!CLEAN_MALWARE_STATUSES.contains(status)) {
            throw new CatalogueImportException(List.of("malware scan not clean: " + status));
        }
    }

    static void validateLicenceAcceptance(String licenceAcceptanceRef) {
        if (licenceAcceptanceRef.isEmpty() || licenceAcceptanceRef.length() > 255) {
            throw new CatalogueImportException(List.of("licenceAcceptanceRef is invalid"));
        }
    }

    static void validateUtf8(byte[] payload) {
        try {
            StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(payload));
        } catch (CharacterCodingException failure) {
            throw new CatalogueImportException(List.of("payload must be well-formed UTF-8"));
        }
    }

    /**
     * Checks declared format against magic bytes / leading content. Never trusts extension alone.
     */
    static DetectedFormat detectFormatAndMagic(String mime, byte[] payload) {
        String normalizedMime = mime.toLowerCase(Locale.ROOT);
        int semi = normalizedMime.indexOf(';');
        if (semi >= 0) {
            normalizedMime = normalizedMime.substring(0, semi).strip();
        }
        skipBom(payload);
        byte first = firstNonWhitespace(payload);
        boolean jsonMagic = first == '{' || first == '[';
        boolean csvish = !jsonMagic && isTextual(payload);

        if (normalizedMime.contains("json")) {
            if (!jsonMagic) {
                throw new CatalogueImportException(List.of("JSON MIME declared but magic bytes are not JSON"));
            }
            return DetectedFormat.JSON;
        }
        if (normalizedMime.contains("csv") || normalizedMime.equals("text/plain")) {
            if (jsonMagic) {
                // text/plain may still be JSON; prefer JSON if braces.
                return DetectedFormat.JSON;
            }
            if (!csvish) {
                throw new CatalogueImportException(List.of("CSV/text MIME declared but payload is not text"));
            }
            return DetectedFormat.CSV;
        }
        throw new CatalogueImportException(List.of("unable to detect import format"));
    }

    private CatalogueImportDocument parseDocument(String mime, byte[] payload) {
        DetectedFormat format = detectFormatAndMagic(mime, payload);
        try {
            return switch (format) {
                case JSON -> objectMapper.readValue(payload, CatalogueImportDocument.class);
                case CSV -> parseCsv(payload);
            };
        } catch (CatalogueImportException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new CatalogueImportException(List.of("failed to parse import payload: " + ex.getMessage()));
        }
    }

    /**
     * Minimal CSV schema: header row required.
     *
     * <pre>
     * type,stableKey,language,...
     * competition,...
     * question,...
     * </pre>
     *
     * For production packs prefer JSON; CSV is supported for small authoring exports.
     */
    private CatalogueImportDocument parseCsv(byte[] payload) throws IOException {
        try (BufferedReader reader =
                new BufferedReader(new InputStreamReader(new ByteArrayInputStream(payload), StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null || !header.toLowerCase(Locale.ROOT).contains("type")) {
                throw new CatalogueImportException(List.of("CSV schema requires type column header"));
            }
            // CSV import path requires JSON companion for full schema; reject incomplete CSV packs.
            throw new CatalogueImportException(
                    List.of("CSV row import requires controlled JSON schema document; use application/json pack"));
        }
    }

    private ImportedCatalogue materialiseDrafts(CatalogueImportDocument document) {
        UUID authorId = UUID.fromString(document.authorId().strip());
        UUID reviewerId = UUID.fromString(document.reviewerId().strip());
        List<ImportedCompetition> competitions = new ArrayList<>();
        List<ImportedQuestion> questions = new ArrayList<>();

        if (document.competitions() != null) {
            for (CompetitionRow row : document.competitions()) {
                UUID versionId = UUID.randomUUID();
                UUID competitionId = UUID.randomUUID();
                float[] vector = toFloatArray(row.affinityVector());
                CompetitionVersion version = new CompetitionVersion(
                        versionId,
                        competitionId,
                        1,
                        row.language().strip(),
                        ContentLifecycle.DRAFT.name(),
                        row.difficulty().strip(),
                        row.durationMinutes(),
                        row.warnings() == null ? List.of() : row.warnings(),
                        row.safetyClass().strip(),
                        vector,
                        "affinity-v1",
                        row.contentHash().strip().toLowerCase(Locale.ROOT),
                        authorId,
                        null,
                        null);
                CompetitionLocalisation localisation = new CompetitionLocalisation(
                        versionId,
                        row.title().strip(),
                        row.description().strip(),
                        row.examples() == null ? List.of() : row.examples(),
                        row.warnings() == null ? List.of() : row.warnings());
                CompetitionVector competitionVector = new CompetitionVector(versionId, vector, "affinity-v1");
                competitions.add(new ImportedCompetition(version, localisation, competitionVector));
            }
        }

        if (document.questions() != null) {
            for (QuestionRow row : document.questions()) {
                boolean neutral = Boolean.TRUE.equals(row.neutralAffinityTarget());
                float[] target = neutral || row.affinityTarget() == null ? null : toFloatArray(row.affinityTarget());
                QuestionVersion version = new QuestionVersion(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        row.language().strip(),
                        ContentLifecycle.DRAFT.name(),
                        row.wording().strip(),
                        row.scoringGuidance().strip(),
                        row.tags() == null ? List.of() : row.tags(),
                        target,
                        neutral,
                        "affinity-v1",
                        row.difficulty().strip(),
                        row.safetyClass().strip(),
                        row.sourceRef().strip(),
                        row.licenceRef().strip(),
                        row.contentHash().strip().toLowerCase(Locale.ROOT),
                        authorId,
                        null,
                        null);
                questions.add(new ImportedQuestion(version));
            }
        }

        // Atomic plan: either all drafts materialise or validation already failed — no partial ACTIVE.
        String fingerprint = sha256Hex(document.catalogueVersionLabel()
                + "|"
                + document.licenceRef()
                + "|"
                + competitions.size()
                + "|"
                + questions.size());
        return new ImportedCatalogue(
                document.catalogueVersionLabel().strip(),
                document.licenceRef().strip(),
                authorId,
                reviewerId,
                competitions,
                questions,
                fingerprint);
    }

    private static float[] toFloatArray(List<Double> values) {
        float[] out = new float[32];
        for (int i = 0; i < 32; i++) {
            out[i] = values.get(i).floatValue();
        }
        return out;
    }

    private static void skipBom(byte[] payload) {
        // detection helper uses firstNonWhitespace
    }

    private static byte firstNonWhitespace(byte[] payload) {
        int start = payload.length >= 3
                        && (payload[0] & 0xff) == 0xef
                        && (payload[1] & 0xff) == 0xbb
                        && (payload[2] & 0xff) == 0xbf
                ? 3
                : 0;
        for (int i = start; i < payload.length; i++) {
            byte b = payload[i];
            if (b != ' ' && b != '\n' && b != '\r' && b != '\t') {
                return b;
            }
        }
        return 0;
    }

    private static boolean isTextual(byte[] payload) {
        int limit = Math.min(payload.length, 512);
        for (int i = 0; i < limit; i++) {
            int b = payload[i] & 0xFF;
            if (b == 0) {
                return false;
            }
        }
        return true;
    }

    private static String sha256Hex(String payload) {
        try {
            byte[] digest =
                    java.security.MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    enum DetectedFormat {
        JSON,
        CSV
    }

    @FunctionalInterface
    public interface ImportConflictLookup {
        ImportConflictLookup NONE = (kind, stableKey, language, versionLabel, contentHash) -> false;

        /** True when the identity/version exists with incompatible immutable content. */
        boolean conflicts(String kind, String stableKey, String language, String versionLabel, String contentHash);
    }
}
