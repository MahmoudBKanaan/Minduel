package com.minduel.assessment.infrastructure.importer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.assessment.domain.AssessmentItem;
import com.minduel.assessment.domain.AssessmentItemLocalisation;
import com.minduel.assessment.domain.AssessmentVersion;
import com.minduel.assessment.domain.ConsistencyPair;
import com.minduel.assessment.domain.ItemWeight;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Item;
import com.minduel.assessment.infrastructure.importer.AssessmentPackDocument.Localisation;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Imports a controlled assessment JSON pack after validation: schema, 100 items, 100×32 weights,
 * stable IDs, English/Arabic localisations, hashes and review metadata (KB affinity catalogue).
 */
public final class AssessmentPackImporter {
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AssessmentPackImporter(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public AssessmentPackImporter() {
        this(new ObjectMapper().findAndRegisterModules(), Clock.systemUTC());
    }

    public ImportedAssessmentPack importJson(String json) {
        Objects.requireNonNull(json, "json");
        try {
            AssessmentPackDocument document = objectMapper.readValue(json, AssessmentPackDocument.class);
            return importDocument(document);
        } catch (IOException ex) {
            throw new IllegalArgumentException("invalid assessment pack JSON", ex);
        }
    }

    public ImportedAssessmentPack importJson(InputStream in) {
        Objects.requireNonNull(in, "in");
        try {
            AssessmentPackDocument document = objectMapper.readValue(in, AssessmentPackDocument.class);
            return importDocument(document);
        } catch (IOException ex) {
            throw new IllegalArgumentException("invalid assessment pack JSON", ex);
        }
    }

    public ImportedAssessmentPack importDocument(AssessmentPackDocument document) {
        AssessmentPackValidator.validate(document);
        // KB §10.3: ACP candidate content is never imported as production-approved / ACTIVE.
        if (Boolean.TRUE.equals(document.productionApproved())) {
            throw new IllegalArgumentException("candidate packs must not be production-approved");
        }
        Instant now = clock.instant();
        UUID authorId = UUID.fromString(document.authorId().strip());
        UUID reviewerId = UUID.fromString(document.reviewerId().strip());
        String contentHash = document.contentHash().strip().toLowerCase(Locale.ROOT);

        UUID versionId = UUID.randomUUID();
        // Always materialise as DRAFT catalogue version (PILOT pack lifecycle maps to DRAFT).
        AssessmentVersion version = AssessmentVersion.draft(
                versionId,
                document.semanticVersion().strip(),
                AssessmentVersion.PRODUCTION_ITEM_COUNT,
                document.algorithmVersion().strip(),
                contentHash,
                now);

        List<ImportedItem> importedItems = new ArrayList<>(100);
        for (Item source : document.items()) {
            UUID itemId = UUID.randomUUID();
            List<BigDecimal> weights = source.weights().stream()
                    .map(w -> BigDecimal.valueOf(w).setScale(6, RoundingMode.HALF_UP))
                    .toList();
            AssessmentItem item = AssessmentItem.withWeights(
                    AssessmentItem.metadata(
                            itemId,
                            versionId,
                            source.stableKey().strip(),
                            source.ordinal(),
                            source.reverseKey(),
                            BigDecimal.valueOf(source.itemQuality()).setScale(5, RoundingMode.HALF_UP),
                            "DRAFT"),
                    weights);
            List<ItemWeight> weightRows = new ArrayList<>(32);
            for (int d = 0; d < 32; d++) {
                weightRows.add(new ItemWeight(itemId, (short) (d + 1), weights.get(d)));
            }
            Localisation en = source.localisations().get("en");
            Localisation ar = source.localisations().get("ar");
            AssessmentItemLocalisation enLoc = new AssessmentItemLocalisation(
                    UUID.randomUUID(),
                    itemId,
                    "en",
                    en.wording().strip(),
                    en.optionA().strip(),
                    en.optionB().strip(),
                    en.wordingHash().strip().toLowerCase(Locale.ROOT),
                    reviewerId);
            AssessmentItemLocalisation arLoc = new AssessmentItemLocalisation(
                    UUID.randomUUID(),
                    itemId,
                    "ar",
                    ar.wording().strip(),
                    ar.optionA().strip(),
                    ar.optionB().strip(),
                    ar.wordingHash().strip().toLowerCase(Locale.ROOT),
                    reviewerId);
            importedItems.add(new ImportedItem(item, weightRows, List.of(enLoc, arLoc)));
        }

        List<ConsistencyPair> pairs = new ArrayList<>();
        if (document.consistencyPairs() != null) {
            for (var pair : document.consistencyPairs()) {
                UUID first = findItemId(importedItems, pair.firstStableKey());
                UUID second = findItemId(importedItems, pair.secondStableKey());
                pairs.add(new ConsistencyPair(
                        UUID.randomUUID(),
                        versionId,
                        first,
                        second,
                        pair.relation(),
                        BigDecimal.valueOf(pair.weight()).setScale(5, RoundingMode.HALF_UP)));
            }
        }

        return new ImportedAssessmentPack(
                version,
                authorId,
                reviewerId,
                List.copyOf(importedItems),
                List.copyOf(pairs),
                contentHash);
    }

    /** Computes SHA-256 of UTF-8 payload for content-hash cross-checks during packaging. */
    public static String sha256Hex(String payload) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static UUID findItemId(List<ImportedItem> items, String stableKey) {
        return items.stream()
                .filter(i -> i.item().stableKey().equals(stableKey.strip()))
                .map(i -> i.item().id())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("unknown stableKey in consistency pair: " + stableKey));
    }

    public record ImportedItem(
            AssessmentItem item, List<ItemWeight> weights, List<AssessmentItemLocalisation> localisations) {
        public ImportedItem {
            weights = List.copyOf(weights);
            localisations = List.copyOf(localisations);
        }
    }

    public record ImportedAssessmentPack(
            AssessmentVersion version,
            UUID authorId,
            UUID reviewerId,
            List<ImportedItem> items,
            List<ConsistencyPair> consistencyPairs,
            String contentHash) {
        public ImportedAssessmentPack {
            items = List.copyOf(items);
            consistencyPairs = List.copyOf(consistencyPairs);
        }

        public int itemCount() {
            return items.size();
        }
    }
}
