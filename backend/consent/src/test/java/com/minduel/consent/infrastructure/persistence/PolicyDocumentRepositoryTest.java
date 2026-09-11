package com.minduel.consent.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.consent.domain.PolicyDocument;
import com.minduel.consent.domain.PolicyDocumentRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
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
@Import(PolicyDocumentRepositoryAdapter.class)
@Testcontainers
class PolicyDocumentRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_policy_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        ConsentRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", PolicyDocumentRepositoryTest::migrationLocations);
    }

    @Autowired
    private PolicyDocumentRepositoryAdapter policies;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndFindsPolicyByStableTypeAndVersion() {
        UUID creatorId = insertAccount();
        PolicyDocument draft = policies.createDraft(draft(UUID.randomUUID(), creatorId, "PRIVACY", "1.0"));

        assertThat(policies.findByTypeAndVersion("PRIVACY", "1.0"))
                .map(PolicyDocument::id)
                .contains(draft.id());
    }

    @Test
    void makerCheckerConstraintRejectsSelfApproval() {
        UUID creatorId = insertAccount();
        PolicyDocument draft = policies.createDraft(draft(UUID.randomUUID(), creatorId, "TERMS", "1.0"));

        assertThat(policies.approve(draft.id(), creatorId)).isFalse();
    }

    @Test
    void duplicatePolicyTypeAndVersionAreForbidden() {
        UUID creatorId = insertAccount();
        policies.createDraft(draft(UUID.randomUUID(), creatorId, "SAFETY", "1.0"));

        assertThatThrownBy(() -> policies.createDraft(draft(UUID.randomUUID(), creatorId, "SAFETY", "1.0")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentApprovalPermitsExactlyOneApprover() throws Exception {
        UUID creatorId = insertAccount();
        UUID firstApprover = insertAccount();
        UUID secondApprover = insertAccount();
        PolicyDocument draft = policies.createDraft(draft(UUID.randomUUID(), creatorId, "COOKIES", "1.0"));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptApproval(start, draft.id(), firstApprover));
            var second = executor.submit(() -> attemptApproval(start, draft.id(), secondApprover));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void approvedPolicyPublishesOnceFromExpectedState() {
        UUID creatorId = insertAccount();
        UUID approverId = insertAccount();
        PolicyDocument draft = policies.createDraft(draft(UUID.randomUUID(), creatorId, "COMMUNITY", "1.0"));
        Instant publishedAt = Instant.parse("2026-07-18T12:00:00Z");

        assertThat(policies.approve(draft.id(), approverId)).isTrue();
        assertThat(policies.publish(draft.id(), publishedAt, publishedAt.plusSeconds(60)))
                .isTrue();
        assertThat(policies.publish(draft.id(), publishedAt, publishedAt.plusSeconds(60)))
                .isFalse();
    }

    @Test
    void effectivePolicyQueryUsesLifecycleEffectiveIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.policy_document "
                                + "WHERE lifecycle='PUBLISHED' AND effective_at <= CURRENT_TIMESTAMP "
                                + "ORDER BY effective_at DESC",
                        String.class));

        assertThat(plan).contains("idx_policy_document_lifecycle_effective");
    }

    @Test
    void stateTransitionsReplaceInapplicableVersionLocking() {
        assertThat(Arrays.stream(PolicyDocumentRepository.class.getMethods()).map(Method::getName))
                .contains("approve", "publish")
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptApproval(CountDownLatch start, UUID documentId, UUID approverId)
            throws InterruptedException {
        start.await();
        return policies.approve(documentId, approverId);
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static PolicyDocument draft(UUID id, UUID creatorId, String type, String version) {
        return new PolicyDocument(
                id,
                type,
                version,
                "DRAFT",
                Optional.empty(),
                Optional.empty(),
                "a".repeat(64),
                creatorId,
                Optional.empty());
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

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = PolicyDocumentEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataPolicyDocumentRepository.class)
    static class PersistenceTestConfiguration {}
}
