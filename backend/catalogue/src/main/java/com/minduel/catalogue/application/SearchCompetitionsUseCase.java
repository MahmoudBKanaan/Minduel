package com.minduel.catalogue.application;

import com.minduel.catalogue.domain.CompetitionLocalisation;
import com.minduel.catalogue.domain.CompetitionLocalisationRepository;
import com.minduel.catalogue.domain.CompetitionVersion;
import com.minduel.catalogue.domain.CompetitionVersionRepository;
import com.minduel.catalogue.domain.ContentLifecycle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authenticated catalogue search (KB §13): only {@link ContentLifecycle#ACTIVE} versions in the exact
 * request language, content-boundary filtering (warnings / safety), optional text search, category and
 * difficulty filters, opaque cursor pagination and a non-identifying activity bucket.
 */
@Service
public class SearchCompetitionsUseCase {
    public static final int DEFAULT_LIMIT = 20;
    public static final Set<String> RESTRICTED_SAFETY_CLASSES =
            Set.of("RESTRICTED", "ADULT", "HIGH_RISK", "UNSAFE");

    private final CompetitionVersionRepository versions;
    private final CompetitionLocalisationRepository localisations;

    public SearchCompetitionsUseCase(
            CompetitionVersionRepository versions, CompetitionLocalisationRepository localisations) {
        this.versions = Objects.requireNonNull(versions, "versions");
        this.localisations = Objects.requireNonNull(localisations, "localisations");
    }

    public ListCompetitionsResult search(ListCompetitionsQuery query, ActorContext actor) {
        if (query == null || actor == null || actor.correlationId() == null) {
            throw new IllegalArgumentException("Competition search context is required");
        }
        if (actor.accountId().isEmpty()) {
            throw new AuthenticationFailureException();
        }
        ListCompetitionsResult result = searchActiveSafeCatalogue(query, actor);
        if (result == null
                || result.activityBucket() == null
                || result.items().size() > query.limit()
                || result.items().stream()
                        .anyMatch(i -> i == null
                                || i.competitionId() == null
                                || i.competitionVersionId() == null
                                || i.title() == null
                                || i.title().isBlank()
                                || i.difficulty() == null)) {
            throw new StateConflictException();
        }
        return result;
    }

    @Transactional(readOnly = true)
    public ListCompetitionsResult searchActiveSafeCatalogue(
            ListCompetitionsQuery query, ActorContext actor) {
        Objects.requireNonNull(query, "query");
        Objects.requireNonNull(actor, "actor");
        String language = query.language().name();

        List<CompetitionVersion> active = versions.findActiveByLanguage(language).stream()
                .filter(v -> v.stage() == ContentLifecycle.ACTIVE)
                .filter(v -> language.equals(v.language()))
                .filter(v -> matchesDifficulty(query.difficulty(), v.difficulty()))
                .sorted(Comparator.comparing(
                                CompetitionVersion::activatedAt,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .reversed()
                        .thenComparing(CompetitionVersion::id))
                .toList();

        UUID afterId = decodeCursor(query.cursor());
        boolean skipping = afterId != null;
        List<ListCompetitionsResult.Item> page = new ArrayList<>(query.limit());
        Set<String> excludedWarnings = normalizeExcluded(query.warningsExcluded());
        Set<String> categories = new HashSet<>(query.categories());
        String search = query.search() == null ? null : query.search().strip().toLowerCase(Locale.ROOT);

        for (CompetitionVersion version : active) {
            if (skipping) {
                if (version.id().equals(afterId)) {
                    skipping = false;
                }
                continue;
            }
            Optional<CompetitionLocalisation> localisation = localisations.findByVersion(version.id());
            if (localisation.isEmpty()) {
                continue;
            }
            CompetitionLocalisation loc = localisation.get();
            if (!passesContentBoundaries(version, loc, excludedWarnings)) {
                continue;
            }
            if (!passesSearch(loc, search)) {
                continue;
            }
            String category = deriveCategory(loc);
            if (!categories.isEmpty() && !categories.contains(category)) {
                continue;
            }
            page.add(toItem(version, loc, category));
            if (page.size() >= query.limit()) {
                break;
            }
        }

        String nextCursor = null;
        if (page.size() == query.limit() && !page.isEmpty()) {
            nextCursor = encodeCursor(page.getLast().competitionVersionId());
        }
        return new ListCompetitionsResult(page, nextCursor, activityBucket(page.size()));
    }

    private static boolean passesContentBoundaries(
            CompetitionVersion version, CompetitionLocalisation loc, Set<String> excludedWarnings) {
        if (RESTRICTED_SAFETY_CLASSES.contains(version.safetyClass().toUpperCase(Locale.ROOT))) {
            return false;
        }
        for (String warning : loc.warnings()) {
            if (excludedWarnings.contains(warning.toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        if (version.contentWarnings() != null) {
            for (String warning : version.contentWarnings()) {
                if (excludedWarnings.contains(warning.toLowerCase(Locale.ROOT))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean passesSearch(CompetitionLocalisation loc, String search) {
        if (search == null || search.isEmpty()) {
            return true;
        }
        String blob = (loc.title() + " " + loc.description()).toLowerCase(Locale.ROOT);
        return blob.contains(search);
    }

    private static boolean matchesDifficulty(
            ListCompetitionsQuery.Difficulty filter, String domainDifficulty) {
        if (filter == null) {
            return true;
        }
        return mapDifficulty(domainDifficulty) == toResultDifficulty(filter);
    }

    private static ListCompetitionsResult.Difficulty toResultDifficulty(
            ListCompetitionsQuery.Difficulty difficulty) {
        return ListCompetitionsResult.Difficulty.valueOf(difficulty.name());
    }

    private static ListCompetitionsResult.Difficulty mapDifficulty(String raw) {
        if (raw == null) {
            return ListCompetitionsResult.Difficulty.INTERMEDIATE;
        }
        String d = raw.strip().toUpperCase(Locale.ROOT);
        return switch (d) {
            case "BEGINNER", "EASY", "LOW" -> ListCompetitionsResult.Difficulty.BEGINNER;
            case "ADVANCED", "HARD", "HIGH" -> ListCompetitionsResult.Difficulty.ADVANCED;
            default -> ListCompetitionsResult.Difficulty.INTERMEDIATE;
        };
    }

    private static String deriveCategory(CompetitionLocalisation loc) {
        if (!loc.examples().isEmpty()) {
            return "FEATURED";
        }
        if (!loc.warnings().isEmpty()) {
            return "GUIDED";
        }
        return "GENERAL";
    }

    private static ListCompetitionsResult.Item toItem(
            CompetitionVersion version, CompetitionLocalisation loc, String category) {
        String summary = loc.description();
        if (summary.length() > 240) {
            summary = summary.substring(0, 237) + "...";
        }
        return new ListCompetitionsResult.Item(
                version.competitionId(),
                version.id(),
                loc.title(),
                summary,
                category,
                mapDifficulty(version.difficulty()),
                loc.warnings());
    }

    /**
     * Safe activity bucket: coarse, non-identifying catalogue pressure signal (not per-user
     * telemetry).
     */
    static ListCompetitionsResult.ActivityBucket activityBucket(int pageSize) {
        if (pageSize <= 0) {
            return ListCompetitionsResult.ActivityBucket.QUIET;
        }
        if (pageSize < 8) {
            return ListCompetitionsResult.ActivityBucket.MODERATE;
        }
        return ListCompetitionsResult.ActivityBucket.ACTIVE;
    }

    private static Set<String> normalizeExcluded(List<String> warningsExcluded) {
        Set<String> out = new HashSet<>();
        for (String warning : warningsExcluded) {
            if (warning != null && !warning.isBlank()) {
                out.add(warning.strip().toLowerCase(Locale.ROOT));
            }
        }
        return out;
    }

    private static String encodeCursor(UUID versionId) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(("v1:" + versionId).getBytes(StandardCharsets.UTF_8));
    }

    private static UUID decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            if (!decoded.startsWith("v1:")) {
                throw new IllegalArgumentException("cursor is invalid");
            }
            return UUID.fromString(decoded.substring(3));
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new IllegalArgumentException("cursor is invalid", ex);
        }
    }
}
