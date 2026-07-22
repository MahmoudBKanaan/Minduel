package com.minduel.catalogue.application;

import com.minduel.catalogue.application.port.CatalogueCacheInvalidationPort;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.domain.ContentLifecycle;
import com.minduel.catalogue.domain.QuestionVersion;
import com.minduel.catalogue.domain.QuestionVersionRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishes an immutable catalogue version fingerprint (semantic label + content hash) and
 * invalidates Android/admin caches (KB content administration / emergency suspension propagation).
 */
@Service
public class CatalogueVersionService {
    private final CompetitionVersionRepository competitionVersions;
    private final QuestionVersionRepository questionVersions;
    private final CatalogueCacheInvalidationPort cacheInvalidation;
    private final Clock clock;
    private final AtomicReference<PublishedCatalogueVersion> current = new AtomicReference<>();

    public CatalogueVersionService(
            CompetitionVersionRepository competitionVersions,
            QuestionVersionRepository questionVersions,
            CatalogueCacheInvalidationPort cacheInvalidation,
            Clock clock) {
        this.competitionVersions = Objects.requireNonNull(competitionVersions, "competitionVersions");
        this.questionVersions = Objects.requireNonNull(questionVersions, "questionVersions");
        this.cacheInvalidation = Objects.requireNonNull(cacheInvalidation, "cacheInvalidation");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public record PublishedCatalogueVersion(
            String catalogueVersion,
            String contentHash,
            Instant publishedAt,
            int activeCompetitionCount,
            int activeQuestionCount) {
        public PublishedCatalogueVersion {
            catalogueVersion =
                    Objects.requireNonNull(catalogueVersion, "catalogueVersion").strip();
            contentHash =
                    Objects.requireNonNull(contentHash, "contentHash").strip().toLowerCase(Locale.ROOT);
            Objects.requireNonNull(publishedAt, "publishedAt");
            if (catalogueVersion.isEmpty() || catalogueVersion.length() > 40) {
                throw new IllegalArgumentException("catalogueVersion is invalid");
            }
            if (!contentHash.matches("^[0-9a-f]{64}$")) {
                throw new IllegalArgumentException("contentHash must be lowercase SHA-256");
            }
            if (activeCompetitionCount < 0 || activeQuestionCount < 0) {
                throw new IllegalArgumentException("counts must be nonnegative");
            }
        }
    }

    public record PublishCommand(String catalogueVersionLabel) {
        public PublishCommand {
            catalogueVersionLabel = Objects.requireNonNull(catalogueVersionLabel, "catalogueVersionLabel")
                    .strip();
            if (catalogueVersionLabel.isEmpty() || catalogueVersionLabel.length() > 40) {
                throw new IllegalArgumentException("catalogueVersionLabel is invalid");
            }
        }
    }

    /**
     * Computes an immutable hash over currently ACTIVE competition and question version identities
     * and content hashes, publishes it as the current catalogue version, and invalidates caches.
     */
    @Transactional(readOnly = true)
    public PublishedCatalogueVersion publish(PublishCommand command) {
        Objects.requireNonNull(command, "command");
        Instant now = clock.instant();

        List<CompetitionVersion> competitions = new ArrayList<>();
        competitions.addAll(competitionVersions.findActiveByLanguage("en"));
        competitions.addAll(competitionVersions.findActiveByLanguage("ar"));
        competitions.sort(Comparator.comparing(CompetitionVersion::id));

        List<QuestionVersion> questions = new ArrayList<>();
        questions.addAll(questionVersions.findActiveByLanguage("en"));
        questions.addAll(questionVersions.findActiveByLanguage("ar"));
        questions.sort(Comparator.comparing(QuestionVersion::id));

        StringBuilder canonical = new StringBuilder();
        canonical
                .append("catalogueVersion=")
                .append(command.catalogueVersionLabel())
                .append('\n');
        for (CompetitionVersion version : competitions) {
            if (version.stage() != ContentLifecycle.ACTIVE) {
                continue;
            }
            canonical
                    .append("C|")
                    .append(version.id())
                    .append('|')
                    .append(version.language())
                    .append('|')
                    .append(version.contentHash())
                    .append('\n');
        }
        for (QuestionVersion version : questions) {
            if (version.stage() != ContentLifecycle.ACTIVE) {
                continue;
            }
            canonical
                    .append("Q|")
                    .append(version.id())
                    .append('|')
                    .append(version.language())
                    .append('|')
                    .append(version.contentHash())
                    .append('\n');
        }

        String contentHash = sha256Hex(canonical.toString());
        PublishedCatalogueVersion published = new PublishedCatalogueVersion(
                command.catalogueVersionLabel(),
                contentHash,
                now,
                (int) competitions.stream()
                        .filter(v -> v.stage() == ContentLifecycle.ACTIVE)
                        .count(),
                (int) questions.stream()
                        .filter(v -> v.stage() == ContentLifecycle.ACTIVE)
                        .count());

        current.set(published);
        cacheInvalidation.invalidateAndroidCatalogueCaches(published.catalogueVersion(), published.contentHash());
        cacheInvalidation.invalidateAdminCatalogueCaches(published.catalogueVersion(), published.contentHash());
        return published;
    }

    public Optional<PublishedCatalogueVersion> current() {
        return Optional.ofNullable(current.get());
    }

    /** Force cache invalidation for the currently published catalogue version (e.g. after suspend). */
    public void invalidateCachesForCurrent() {
        PublishedCatalogueVersion published = current.get();
        if (published == null) {
            return;
        }
        cacheInvalidation.invalidateAndroidCatalogueCaches(published.catalogueVersion(), published.contentHash());
        cacheInvalidation.invalidateAdminCatalogueCaches(published.catalogueVersion(), published.contentHash());
    }

    static String sha256Hex(String payload) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
