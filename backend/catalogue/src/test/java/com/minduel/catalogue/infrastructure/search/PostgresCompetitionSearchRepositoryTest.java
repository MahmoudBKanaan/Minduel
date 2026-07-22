package com.minduel.catalogue.infrastructure.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.catalogue.infrastructure.search.CompetitionSearchCriteria.SortDirection;
import com.minduel.catalogue.infrastructure.search.CompetitionSearchCriteria.SortField;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

final class PostgresCompetitionSearchRepositoryTest {

    @Test
    void orderByClauseUsesAllowListedSortOnly() {
        CompetitionSearchCriteria relevance = new CompetitionSearchCriteria(
                "en", "debate", null, List.of(), SortField.RELEVANCE, SortDirection.DESC, 20, null);
        String order = PostgresCompetitionSearchRepository.orderByClause(relevance);
        assertTrue(order.contains("rank_score"));
        assertTrue(order.toUpperCase(Locale.ROOT).contains("DESC"));
        assertFalse(containsForbidden(order));

        CompetitionSearchCriteria title = new CompetitionSearchCriteria(
                "ar", null, "MEDIUM", List.of(), SortField.TITLE, SortDirection.ASC, 10, null);
        assertTrue(PostgresCompetitionSearchRepository.orderByClause(title).contains("l.title"));
        assertTrue(PostgresCompetitionSearchRepository.orderByClause(title)
                .toUpperCase(Locale.ROOT)
                .contains("ASC"));

        CompetitionSearchCriteria activated = new CompetitionSearchCriteria(
                "en", null, null, List.of(), SortField.ACTIVATED_AT, SortDirection.DESC, 5, null);
        assertTrue(PostgresCompetitionSearchRepository.orderByClause(activated).contains("v.activated_at"));
    }

    @Test
    void parseSortRejectsUserSqlFragments() {
        assertEquals(SortField.RELEVANCE, PostgresCompetitionSearchRepository.parseSortField(null));
        assertEquals(SortField.TITLE, PostgresCompetitionSearchRepository.parseSortField("title"));
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresCompetitionSearchRepository.parseSortField("title; drop table x"));
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresCompetitionSearchRepository.parseSortField("v.activated_at DESC --"));
        assertThrows(
                IllegalArgumentException.class,
                () -> PostgresCompetitionSearchRepository.parseSortDirection("DESC; DELETE"));
        assertEquals(SortDirection.ASC, PostgresCompetitionSearchRepository.parseSortDirection("asc"));
    }

    @Test
    void rankExpressionIsParameterisedAndContainsNoUserConcatenationMarkers() {
        CompetitionSearchCriteria withQuery = new CompetitionSearchCriteria(
                "en", "hello world", null, List.of(), SortField.RELEVANCE, SortDirection.DESC, 20, null);
        String rank = PostgresCompetitionSearchRepository.rankExpression(withQuery);
        assertTrue(rank.contains(":query"));
        assertTrue(rank.contains("websearch_to_tsquery"));
        assertTrue(rank.contains("similarity"));
        assertFalse(rank.contains("hello world"));
        for (String token : PostgresCompetitionSearchRepository.forbiddenUserSyntaxTokens()) {
            assertFalse(rank.toLowerCase(Locale.ROOT).contains(token.strip()), token);
        }

        CompetitionSearchCriteria empty = new CompetitionSearchCriteria(
                "en", null, null, List.of(), SortField.RELEVANCE, SortDirection.DESC, 20, null);
        assertEquals("0::float8", PostgresCompetitionSearchRepository.rankExpression(empty));
    }

    @Test
    void criteriaRejectInvalidLanguageLimitAndQueryLength() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompetitionSearchCriteria(
                        "fr", "q", null, List.of(), SortField.RELEVANCE, SortDirection.DESC, 20, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompetitionSearchCriteria(
                        "en", "q", null, List.of(), SortField.RELEVANCE, SortDirection.DESC, 0, null));
        assertThrows(
                IllegalArgumentException.class,
                () -> new CompetitionSearchCriteria(
                        "en",
                        "x".repeat(101),
                        null,
                        List.of(),
                        SortField.RELEVANCE,
                        SortDirection.DESC,
                        20,
                        null));
    }

    @Test
    void cursorPredicateNeverEmbedsUserIdentifiers() {
        CompetitionSearchCriteria c = new CompetitionSearchCriteria(
                "en",
                "x",
                null,
                List.of(),
                SortField.ACTIVATED_AT,
                SortDirection.DESC,
                20,
                java.util.UUID.randomUUID());
        String predicate = PostgresCompetitionSearchRepository.cursorPredicate(c);
        assertTrue(predicate.contains(":afterId"));
        assertFalse(predicate.contains(c.afterVersionId().toString()));
    }

    private static boolean containsForbidden(String sql) {
        String lower = sql.toLowerCase(Locale.ROOT);
        return PostgresCompetitionSearchRepository.forbiddenUserSyntaxTokens().stream()
                .anyMatch(lower::contains);
    }
}
