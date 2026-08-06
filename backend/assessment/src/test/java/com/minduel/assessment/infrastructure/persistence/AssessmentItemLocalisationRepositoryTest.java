package com.minduel.assessment.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.assessment.domain.AssessmentItemLocalisation;
import com.minduel.assessment.domain.AssessmentItemLocalisationRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ContextConfiguration(classes = AffinityDimensionRepositoryTest.PersistenceTestConfiguration.class)
@Import(AssessmentItemLocalisationRepositoryAdapter.class)
@Testcontainers
class AssessmentItemLocalisationRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_assessment_item_localisation_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        AssessmentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", AssessmentItemLocalisationRepositoryTest::migrationLocations);
    }

    @Autowired
    private AssessmentItemLocalisationRepositoryAdapter localisations;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndRetrievesEnglishAndArabicContentForOneItem() {
        UUID itemId = insertAssessmentItem();
        UUID reviewer = insertAccount();
        AssessmentItemLocalisation english = localisations.create(
                localisation(UUID.randomUUID(), itemId, "en", "Choose the closer option", "Quiet", "Social", reviewer));
        AssessmentItemLocalisation arabic = localisations.create(
                localisation(UUID.randomUUID(), itemId, "ar", "اختر الخيار الأقرب", "هادئ", "اجتماعي", reviewer));

        assertThat(localisations.findByItemAndLanguage(itemId, "en")).contains(english);
        assertThat(localisations.findByItem(itemId))
                .extracting(AssessmentItemLocalisation::id)
                .containsExactly(arabic.id(), english.id());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void itemReviewerLanguageTextAndHashConstraintsAreEnforced() {
        UUID itemId = insertAssessmentItem();
        UUID reviewer = insertAccount();
        assertInvalid(UUID.randomUUID(), "en", "Wording", "A", "B", reviewer, "a".repeat(64));
        assertInvalid(itemId, "en", "Wording", "A", "B", UUID.randomUUID(), "a".repeat(64));
        assertInvalid(itemId, "fr", "Wording", "A", "B", reviewer, "a".repeat(64));
        assertInvalid(itemId, "en", " ", "A", "B", reviewer, "a".repeat(64));
        assertInvalid(itemId, "en", "Wording", " ", "B", reviewer, "a".repeat(64));
        assertInvalid(itemId, "en", "Wording", "A", " ", reviewer, "a".repeat(64));
        assertInvalid(itemId, "en", "Wording", "A", "B", reviewer, "invalid");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateItemLanguageIsForbidden() {
        UUID itemId = insertAssessmentItem();
        localisations.create(localisation(UUID.randomUUID(), itemId, "en", "First", "A", "B", null));

        assertThatThrownBy(() ->
                        localisations.create(localisation(UUID.randomUUID(), itemId, "en", "Second", "A", "B", null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateItemLanguagePermitsExactlyOneWinner() throws Exception {
        UUID itemId = insertAssessmentItem();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptCreate(start, itemId));
            var second = executor.submit(() -> attemptCreate(start, itemId));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void itemLanguageLookupUsesUniqueIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.assessment_item_localisation "
                                + "WHERE assessment_item_id='00000000-0000-0000-0000-000000000001'::uuid AND language='en'",
                        String.class));
        assertThat(plan).contains("uq_assessment_item_localisation_item_language");
    }

    @Test
    void immutableLocalisationsHaveNoOptimisticUpdateOrGenericMutationSurface() {
        assertThat(Arrays.stream(AssessmentItemLocalisationRepository.class.getMethods())
                        .map(Method::getName))
                .contains("create", "findByItemAndLanguage", "findByItem")
                .doesNotContain("update", "save", "delete", "findAll");
    }

    private boolean attemptCreate(CountDownLatch start, UUID itemId) throws InterruptedException {
        start.await();
        try {
            localisations.create(localisation(UUID.randomUUID(), itemId, "en", "Wording", "A", "B", null));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private void assertInvalid(
            UUID itemId, String language, String wording, String optionA, String optionB, UUID reviewer, String hash) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource)
                        .update("""
                        INSERT INTO minduel.assessment_item_localisation
                            (id, assessment_item_id, language, wording, option_a, option_b,
                             wording_hash, reviewed_by)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """, UUID.randomUUID(), itemId, language, wording, optionA, optionB, hash, reviewer))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertAccount() {
        UUID id = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", id);
        return id;
    }

    private UUID insertAssessmentItem() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID versionId = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO minduel.assessment_version
                    (id, semantic_version, lifecycle, expected_items, algorithm_version, content_hash, created_at)
                VALUES (?, ?, 'DRAFT', 100, 'affinity-v1', ?, ?)
                """,
                versionId,
                versionId.toString().substring(0, 30),
                "a".repeat(64),
                Timestamp.from(Instant.parse("2026-07-18T12:00:00Z")));
        UUID itemId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO minduel.assessment_item
                    (id, assessment_version_id, stable_key, ordinal, reverse_key, item_quality, lifecycle)
                VALUES (?, ?, 'item-001', 1, false, 0.75000, 'DRAFT')
                """, itemId, versionId);
        return itemId;
    }

    private static AssessmentItemLocalisation localisation(
            UUID id, UUID itemId, String language, String wording, String optionA, String optionB, UUID reviewer) {
        return new AssessmentItemLocalisation(
                id, itemId, language, wording, optionA, optionB, "a".repeat(64), reviewer);
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return locations(application, identity);
            }
            application = current.resolve("application/src/main/resources/db/migration");
            identity = current.resolve("identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return locations(application, identity);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static String locations(Path application, Path identity) {
        return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }
}
