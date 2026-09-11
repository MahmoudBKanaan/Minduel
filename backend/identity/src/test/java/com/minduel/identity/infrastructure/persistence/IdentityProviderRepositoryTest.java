package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.identity.domain.IdentityProvider;
import com.minduel.identity.domain.IdentityProviderRepository;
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
@ContextConfiguration(classes = AccountRepositoryTest.PersistenceTestConfiguration.class)
@Import(IdentityProviderRepositoryAdapter.class)
@Testcontainers
class IdentityProviderRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_identity_provider_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        IdentityRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", IdentityProviderRepositoryTest::migrationLocations);
    }

    @Autowired
    private IdentityProviderRepositoryAdapter providers;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndExecutesDomainSpecificQueries() {
        UUID accountId = insertAccount();
        IdentityProvider provider = provider(UUID.randomUUID(), accountId, "issuer-a", "subject-a");

        IdentityProvider linked = providers.link(provider);

        assertThat(providers.findByIssuerAndSubject("issuer-a", "subject-a"))
                .map(IdentityProvider::id)
                .contains(linked.id());
        assertThat(providers.findByAccountId(accountId))
                .extracting(IdentityProvider::id)
                .containsExactly(linked.id());
    }

    @Test
    void accountForeignKeyRejectsUnknownOwner() {
        IdentityProvider provider = provider(UUID.randomUUID(), UUID.randomUUID(), "issuer-fk", "subject-fk");

        assertThatThrownBy(() -> providers.link(provider)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateIssuerAndSubjectAreForbidden() {
        UUID accountId = insertAccount();
        providers.link(provider(UUID.randomUUID(), accountId, "issuer-duplicate", "subject-duplicate"));

        assertThatThrownBy(() ->
                        providers.link(provider(UUID.randomUUID(), accountId, "issuer-duplicate", "subject-duplicate")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDuplicateLinksPermitExactlyOneWinner() throws Exception {
        UUID accountId = insertAccount();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptLink(start, accountId));
            var second = executor.submit(() -> attemptLink(start, accountId));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void accountLookupUsesCompositeOwnershipIndex() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String plan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.identity_provider "
                                + "WHERE account_id = '00000000-0000-0000-0000-000000000001'::uuid",
                        String.class));

        assertThat(plan).contains("idx_identity_provider_account_id");
    }

    @Test
    void appendOnlyProviderLinksHaveNoOptimisticUpdateCommand() {
        assertThat(Arrays.stream(IdentityProviderRepository.class.getMethods()).map(Method::getName))
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptLink(CountDownLatch start, UUID accountId) throws InterruptedException {
        start.await();
        try {
            providers.link(provider(UUID.randomUUID(), accountId, "issuer-concurrent", "subject-concurrent"));
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource).update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static IdentityProvider provider(UUID id, UUID accountId, String issuer, String subject) {
        return new IdentityProvider(
                id,
                accountId,
                issuer,
                subject,
                Optional.of(new byte[] {1, 2, 3}),
                true,
                Instant.parse("2026-07-18T12:00:00Z"));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            for (Path candidate : new Path[] {
                current.resolve("backend/application/src/main/resources/db/migration"),
                current.resolve("application/src/main/resources/db/migration")
            }) {
                if (Files.isDirectory(candidate)) {
                    return "filesystem:"
                            + candidate.toAbsolutePath().toString().replace('\\', '/')
                            + ",classpath:db/migration";
                }
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate application database migrations");
    }
}
