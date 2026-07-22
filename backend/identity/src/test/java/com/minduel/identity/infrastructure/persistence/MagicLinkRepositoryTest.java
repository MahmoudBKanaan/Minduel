package com.minduel.identity.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.identity.domain.MagicLink;
import com.minduel.identity.domain.MagicLinkRepository;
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
@Import(MagicLinkRepositoryAdapter.class)
@Testcontainers
class MagicLinkRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer postgres = new PostgreSQLContainer(POSTGRES_18)
            .withDatabaseName("minduel_magic_link_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        IdentityRepositoryMigrations.migrate(postgres, migrationLocations());
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", MagicLinkRepositoryTest::migrationLocations);
    }

    @Autowired
    private MagicLinkRepositoryAdapter magicLinks;

    @Autowired
    private DataSource dataSource;

    @Test
    void insertsAndExecutesDomainSpecificQueries() {
        MagicLink issued = magicLinks.issue(magicLink(UUID.randomUUID(), new byte[] {1}, new byte[] {2}));
        Instant now = issued.requestedAt().plusSeconds(1);

        assertThat(magicLinks.findRedeemableByTokenHash(new byte[] {2}, now))
                .map(MagicLink::id)
                .contains(issued.id());
        assertThat(magicLinks.findLatestActiveByEmailHash(new byte[] {1}, now))
                .map(MagicLink::id)
                .contains(issued.id());
    }

    @Test
    void languageAndExpiryConstraintsAreEnforced() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        assertThatThrownBy(() -> jdbc.update(
                        """
                        INSERT INTO minduel.magic_link
                            (id, email_lookup_hash, email_ciphertext, token_hash, requested_at,
                             expires_at, request_ip_hash, language)
                        VALUES (?, ?, ?, ?, ?::timestamptz, ?::timestamptz, ?, 'de')
                        """,
                        UUID.randomUUID(),
                        new byte[] {1},
                        new byte[] {2},
                        new byte[] {3},
                        "2026-07-18T12:00:00Z",
                        "2026-07-18T11:59:59Z",
                        new byte[] {4}))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateTokenHashIsForbidden() {
        byte[] tokenHash = {7};
        magicLinks.issue(magicLink(UUID.randomUUID(), new byte[] {5}, tokenHash));

        assertThatThrownBy(() -> magicLinks.issue(magicLink(UUID.randomUUID(), new byte[] {6}, tokenHash)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentRedemptionPermitsExactlyOneWinner() throws Exception {
        byte[] tokenHash = {8, 9};
        MagicLink issued = magicLinks.issue(magicLink(UUID.randomUUID(), new byte[] {10}, tokenHash));
        Instant redeemedAt = issued.requestedAt().plusSeconds(30);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> attemptRedemption(start, tokenHash, redeemedAt));
            var second = executor.submit(() -> attemptRedemption(start, tokenHash, redeemedAt));
            start.countDown();

            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    void primaryQueriesUseTokenAndEmailExpiryIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET LOCAL enable_seqscan = off");
        String emailPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.magic_link "
                                + "WHERE email_lookup_hash='\\x01'::bytea AND expires_at > CURRENT_TIMESTAMP",
                        String.class));
        String tokenPlan = String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.magic_link WHERE token_hash='\\x02'::bytea", String.class));

        assertThat(emailPlan).contains("idx_magic_link_email_lookup_expires");
        assertThat(tokenPlan).contains("uq_magic_link_token_hash");
    }

    @Test
    void compareAndSetRedemptionReplacesInapplicableVersionLocking() {
        assertThat(Arrays.stream(MagicLinkRepository.class.getMethods()).map(Method::getName))
                .contains("redeem")
                .doesNotContain("update", "save", "delete");
    }

    private boolean attemptRedemption(CountDownLatch start, byte[] tokenHash, Instant redeemedAt)
            throws InterruptedException {
        start.await();
        return magicLinks.redeem(tokenHash, redeemedAt);
    }

    private static MagicLink magicLink(UUID id, byte[] emailLookupHash, byte[] tokenHash) {
        Instant requestedAt = Instant.parse("2026-07-18T12:00:00Z");
        return new MagicLink(
                id,
                emailLookupHash,
                new byte[] {11, 12},
                tokenHash,
                requestedAt,
                requestedAt.plusSeconds(600),
                Optional.empty(),
                new byte[] {13, 14},
                "en");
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
