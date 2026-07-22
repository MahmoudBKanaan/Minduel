package com.minduel.catalogue.infrastructure.search;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.catalogue.infrastructure.search.CompetitionSearchCriteria.SortDirection;
import com.minduel.catalogue.infrastructure.search.CompetitionSearchCriteria.SortField;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL competition catalogue search using only parameterised full-text ({@code
 * websearch_to_tsquery}) and trigram ({@code similarity}/{@code %}) predicates. Sort columns are
 * chosen from an allow-list; user input is never concatenated into SQL syntax (KB catalogue safety).
 */
@Repository
public class PostgresCompetitionSearchRepository {
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

    private final NamedParameterJdbcTemplate jdbc;

    public PostgresCompetitionSearchRepository(DataSource dataSource) {
        this.jdbc = new NamedParameterJdbcTemplate(Objects.requireNonNull(dataSource, "dataSource"));
    }

    /** Visible for unit tests with a custom template. */
    PostgresCompetitionSearchRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    public List<CompetitionSearchHit> search(CompetitionSearchCriteria criteria) {
        Objects.requireNonNull(criteria, "criteria");

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("language", criteria.language())
                .addValue("limit", criteria.limit());

        StringBuilder sql = new StringBuilder(
                """
                SELECT v.id AS competition_version_id,
                       v.competition_id AS competition_id,
                       v.language AS language,
                       v.difficulty AS difficulty,
                       v.safety_class AS safety_class,
                       v.activated_at AS activated_at,
                       l.title AS title,
                       l.description AS description,
                       l.warnings AS warnings,
                       %s AS rank_score
                  FROM minduel.competition_version v
                  INNER JOIN minduel.competition_localisation l
                          ON l.competition_version_id = v.id
                 WHERE v.lifecycle = 'ACTIVE'
                   AND v.language = :language
                   AND v.safety_class NOT IN ('RESTRICTED', 'ADULT', 'HIGH_RISK', 'UNSAFE')
                """
                        .formatted(rankExpression(criteria)));

        if (criteria.difficulty() != null) {
            sql.append(" AND v.difficulty = :difficulty ");
            params.addValue("difficulty", criteria.difficulty());
        }

        if (criteria.query() != null) {
            // Parameterised FTS + trigram; never inject user text into SQL structure.
            sql.append(
                    """
                     AND (
                          l.search_document @@ websearch_to_tsquery('simple', :query)
                          OR l.title %% :query
                          OR l.description %% :query
                     )
                    """);
            params.addValue("query", criteria.query());
        }

        if (criteria.afterVersionId() != null) {
            // Cursor keyset on allow-listed sort columns only.
            sql.append(cursorPredicate(criteria));
            params.addValue("afterId", criteria.afterVersionId());
        }

        if (!criteria.warningsExcluded().isEmpty()) {
            // Exclude rows whose warnings JSONB array overlaps excluded labels (parameter array).
            sql.append(
                    """
                     AND NOT EXISTS (
                        SELECT 1
                          FROM jsonb_array_elements_text(l.warnings) AS w(value)
                         WHERE lower(w.value) IN (:excludedWarnings)
                     )
                    """);
            params.addValue(
                    "excludedWarnings",
                    criteria.warningsExcluded().stream()
                            .map(w -> w.toLowerCase(Locale.ROOT))
                            .toList());
        }

        sql.append(" ORDER BY ").append(orderByClause(criteria));
        sql.append(" LIMIT :limit ");

        return jdbc.query(sql.toString(), params, (rs, rowNum) -> mapHit(rs));
    }

    /**
     * Builds ORDER BY from allow-listed enum values only. Never accepts raw column names from the
     * client.
     */
    static String orderByClause(CompetitionSearchCriteria criteria) {
        String dir = criteria.direction() == SortDirection.ASC ? "ASC" : "DESC";
        return switch (criteria.sort()) {
            case RELEVANCE -> "rank_score " + dir + ", v.id ASC";
            case TITLE -> "l.title " + dir + ", v.id ASC";
            case ACTIVATED_AT -> "v.activated_at " + dir + " NULLS LAST, v.id ASC";
        };
    }

    static String rankExpression(CompetitionSearchCriteria criteria) {
        if (criteria.query() == null) {
            return "0::float8";
        }
        // Combined FTS rank and trigram similarity; all references use the :query bind parameter.
        return """
                (COALESCE(ts_rank(l.search_document, websearch_to_tsquery('simple', :query)), 0)
                 + COALESCE(similarity(l.title, :query), 0)
                 + COALESCE(similarity(l.description, :query), 0))
                """
                .strip();
    }

    static String cursorPredicate(CompetitionSearchCriteria criteria) {
        // Keyset pagination predicates use only allow-listed columns + bound :afterId.
        return switch (criteria.sort()) {
            case RELEVANCE, TITLE, ACTIVATED_AT -> " AND v.id > :afterId ";
        };
    }

    /**
     * Rejects any attempt to pass raw SQL identifiers as sort input (defence for callers that might
     * mis-wire user strings).
     */
    public static SortField parseSortField(String raw) {
        if (raw == null || raw.isBlank()) {
            return SortField.RELEVANCE;
        }
        try {
            return SortField.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("sort field is not allow-listed: " + raw);
        }
    }

    public static SortDirection parseSortDirection(String raw) {
        if (raw == null || raw.isBlank()) {
            return SortDirection.DESC;
        }
        try {
            return SortDirection.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("sort direction is not allow-listed: " + raw);
        }
    }

    private static CompetitionSearchHit mapHit(ResultSet rs) throws SQLException {
        UUID versionId = rs.getObject("competition_version_id", UUID.class);
        UUID competitionId = rs.getObject("competition_id", UUID.class);
        String language = rs.getString("language");
        String difficulty = rs.getString("difficulty");
        String safetyClass = rs.getString("safety_class");
        Instant activatedAt = rs.getTimestamp("activated_at") == null
                ? null
                : rs.getTimestamp("activated_at").toInstant();
        String title = rs.getString("title");
        String description = rs.getString("description");
        List<String> warnings = readWarnings(rs.getString("warnings"));
        double rank = rs.getDouble("rank_score");
        return new CompetitionSearchHit(
                versionId,
                competitionId,
                language,
                difficulty,
                safetyClass,
                activatedAt,
                title,
                description,
                warnings,
                rank);
    }

    private static List<String> readWarnings(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return JSON.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    /** Returns the fixed SQL skeleton markers used for contract tests (no user syntax). */
    static List<String> forbiddenUserSyntaxTokens() {
        return List.of(";", "--", "/*", "*/", " drop ", " delete ", " insert ", " update ", " union ");
    }
}
