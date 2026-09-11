package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.consent.domain.PolicyLocalisation;
import com.minduel.consent.domain.PolicyLocalisationRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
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
@ContextConfiguration(classes = PolicyDocumentRepositoryTest.PersistenceTestConfiguration.class)
@Import(PolicyLocalisationRepositoryAdapter.class)
@Testcontainers
class PolicyLocalisationRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_policy_localisation_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ConsentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", PolicyLocalisationRepositoryTest::migrationLocations);
    }

    @Autowired
    private PolicyLocalisationRepositoryAdapter localisations;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndExecutesDocumentLanguageQueries() {
        UUID documentId = insertPolicyDocument();
        PolicyLocalisation english = localisations.add(localisation(UUID.randomUUID(), documentId, "en"));

        assertThat(localisations.findByDocumentAndLanguage(documentId, "en"))
                .map(PolicyLocalisation::id)
                .contains(english.id());
        assertThat(localisations.findByDocument(documentId))
                .extracting(PolicyLocalisation::id)
                .containsExactly(english.id());
    }

    @Test
    void languageAndDocumentForeignKeyConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update("""
                        INSERT INTO minduel.policy_localisation
                            (id, policy_document_id, language, title, body, body_hash)
                        VALUES (?, ?, 'de', 'Title', 'Body', ?)
                        """, UUID.randomUUID(), UUID.randomUUID(), "b".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateDocumentLanguageIsForbidden() {
        UUID documentId = insertPolicyDocument();
        localisations.add(localisation(UUID.randomUUID(), documentId, "ar"));

        assertThatThrownBy(() -> localisations.add(localisation(UUID.randomUUID(), documentId, "ar")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateLocalisationPermitsExactlyOneWinner() throws Exception {
        UUID documentId = insertPolicyDocument();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptAdd(start, documentId));
            var second = executor.submit(() -> attemptAdd(start, documentId));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryDocumentLanguageQueryUsesUniqueIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.policy_localisation "
                                + "WHERE policy_document_id=gen_random_uuid() AND language='en'",
                        String.class));

        assertThat(plan).contains("uq_policy_localisation_document_language");
    }

    @Test
    void appendOnlyLocalisationsHaveNoOptimisticUpdateCommand() {
        assertThat(Arrays.stream(PolicyLocalisationRepository.class.getMethods())
                        .map(Method::getName))
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptAdd(CountDownLatch start, UUID documentId) throws InterruptedException {
        start.await();
        try {
            localisations.add(localisation(UUID.randomUUID(), documentId, "en"));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private UUID insertPolicyDocument() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID creatorId = UUID.randomUUID();
        UUID documentId = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", creatorId);
        jdbc.update("""
                INSERT INTO minduel.policy_document
                    (id, policy_type, version, lifecycle, content_hash, created_by)
                VALUES (?, 'PRIVACY', ?, 'DRAFT', ?, ?)
                """, documentId, UUID.randomUUID().toString(), "a".repeat(64), creatorId);
        return documentId;
    }

    private static PolicyLocalisation localisation(UUID id, UUID documentId, String language) {
        return new PolicyLocalisation(
                id,
                documentId,
                language,
                language.equals("en") ? "Privacy" : "الخصوصية",
                language.equals("en") ? "Policy body" : "نص السياسة",
                "b".repeat(64));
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
        return "filesystem:"
                + application.toAbsolutePath().toString().replace('\\', '/')
                + ",filesystem:"
                + identity.toAbsolutePath().toString().replace('\\', '/')
                + ",classpath:db/migration";
    }
}
