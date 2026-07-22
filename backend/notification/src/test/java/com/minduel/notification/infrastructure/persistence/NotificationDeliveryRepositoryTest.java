package com.minduel.notification.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.minduel.notification.domain.NotificationDelivery;
import com.minduel.notification.domain.NotificationDeliveryRepository;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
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
@ContextConfiguration(classes = NotificationDeliveryRepositoryTest.PersistenceTestConfiguration.class)
@Import(NotificationDeliveryRepositoryAdapter.class)
@Testcontainers
class NotificationDeliveryRepositoryTest {
    private static final DockerImageName POSTGRES_18 = DockerImageName.parse(
                    "pgvector/pgvector:0.8.1-pg18-trixie@sha256:2fd905ba95f99a51be207d0ff0b8d5b8538cbce7e9083b3ccfa65b93bb28b938")
            .asCompatibleSubstituteFor("postgres");

    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(POSTGRES_18)
            .withDatabaseName("minduel_notification_delivery_repository")
            .withUsername("postgres")
            .withPassword("test-only");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", postgres::getDriverClassName);
        registry.add("spring.flyway.locations", NotificationDeliveryRepositoryTest::migrationLocations);
    }

    @Autowired
    private NotificationDeliveryRepositoryAdapter deliveries;

    @Autowired
    private DataSource dataSource;

    @Test
    void recordsAndQueriesDomainDeliveriesWithoutPayloadColumns() {
        UUID accountId = insertAccount();
        NotificationDelivery delivery = delivery(accountId, UUID.randomUUID(), UUID.randomUUID());
        deliveries.record(delivery);
        assertThat(deliveries.findById(delivery.id())).contains(delivery);
        assertThat(deliveries.findByEventAndAccount(delivery.eventId(), accountId)).contains(delivery);
        assertThat(deliveries.findAccountDeliveries(accountId)).containsExactly(delivery);
        assertThat(deliveries.findByStatus("PENDING")).contains(delivery);
        assertThat(columnNames()).doesNotContain("payload", "body", "token_ciphertext");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void foreignKeysLanguageStatusAndDeliveryInvariantsAreEnforced() {
        UUID accountId = insertAccount();
        assertInvalid(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "match.found",
                "en",
                "PENDING",
                null,
                0,
                CREATED,
                null);
        assertInvalid(accountId, UUID.randomUUID(), " ", "en", "PENDING", null, 0, CREATED, null);
        assertInvalid(accountId, UUID.randomUUID(), "match.found", "de", "PENDING", null, 0, CREATED, null);
        assertInvalid(
                accountId, UUID.randomUUID(), "match.found", "en", "UNKNOWN", null, 0, CREATED, null);
        assertInvalid(accountId, UUID.randomUUID(), "match.found", "en", "PENDING", null, -1, CREATED, null);
        assertInvalid(
                accountId,
                UUID.randomUUID(),
                "match.found",
                "en",
                "DELIVERED",
                null,
                1,
                CREATED,
                null);
        assertInvalid(
                accountId,
                UUID.randomUUID(),
                "match.found",
                "en",
                "PENDING",
                null,
                0,
                CREATED,
                CREATED.plusSeconds(1));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void uniqueEventAccountAndConcurrentIdentityAreForbidden() throws Exception {
        UUID accountId = insertAccount();
        UUID eventId = UUID.randomUUID();
        deliveries.record(delivery(accountId, UUID.randomUUID(), eventId));
        assertThatThrownBy(() -> deliveries.record(delivery(accountId, UUID.randomUUID(), eventId)))
                .isInstanceOf(DataIntegrityViolationException.class);

        UUID concurrentId = UUID.randomUUID();
        UUID concurrentAccount = insertAccount();
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfter(
                    start, delivery(concurrentAccount, concurrentId, UUID.randomUUID())));
            var second = executor.submit(() -> recordAfter(
                    start, delivery(concurrentAccount, concurrentId, UUID.randomUUID())));
            start.countDown();
            assertThat(Arrays.asList(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void optimisticTransitionAllowsOneWriterAndRejectsStaleValues() throws Exception {
        NotificationDelivery concurrent =
                deliveries.record(delivery(insertAccount(), UUID.randomUUID(), UUID.randomUUID()));
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var sent = executor.submit(
                    () -> transitionAfter(start, concurrent.id(), "SENT", "msg-1", 1, null));
            var failed = executor.submit(
                    () -> transitionAfter(start, concurrent.id(), "FAILED", null, 1, null));
            start.countDown();
            assertThat(Arrays.asList(sent.get(), failed.get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(deliveries.transition(concurrent.id(), "PENDING", "SENT", "msg-2", 2, null))
                .isFalse();

        NotificationDelivery sequential =
                deliveries.record(delivery(insertAccount(), UUID.randomUUID(), UUID.randomUUID()));
        assertThat(deliveries.transition(sequential.id(), "PENDING", "SENT", "msg-seq", 1, null))
                .isTrue();
        assertThat(deliveries.transition(
                        sequential.id(), "SENT", "DELIVERED", "msg-seq", 2, DELIVERED))
                .isTrue();
        assertThat(deliveries.transition(
                        sequential.id(), "SENT", "DELIVERED", "msg-seq", 3, DELIVERED))
                .isFalse();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void primaryQueriesHaveSupportingIndexes() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("SET enable_seqscan = off");
        assertThat(explain(
                        jdbc,
                        "WHERE account_id='00000000-0000-0000-0000-000000000001' "
                                + "ORDER BY created_at DESC"))
                .contains("idx_notification_delivery_account_created");
        assertThat(explain(jdbc, "WHERE status='PENDING' ORDER BY created_at"))
                .contains("idx_notification_delivery_status_created");
        assertThat(explain(
                        jdbc,
                        "WHERE event_id='00000000-0000-0000-0000-000000000001' "
                                + "AND account_id='00000000-0000-0000-0000-000000000002'"))
                .contains("uq_notification_delivery_event_account");
    }

    @Test
    void repositoryBoundaryExposesOnlyDomainOperations() {
        assertThat(NotificationDeliveryRepository.class.getDeclaredMethods())
                .extracting(Method::getName)
                .containsExactlyInAnyOrder(
                        "record",
                        "findById",
                        "findByEventAndAccount",
                        "findAccountDeliveries",
                        "findByStatus",
                        "transition");
        assertThat(NotificationDeliveryRepository.class.getDeclaredMethods())
                .allSatisfy(method -> assertThat(method.getReturnType())
                        .isNotEqualTo(NotificationDeliveryEntity.class));
    }

    private boolean recordAfter(CountDownLatch start, NotificationDelivery delivery)
            throws InterruptedException {
        start.await();
        try {
            deliveries.record(delivery);
            return true;
        } catch (DataIntegrityViolationException expected) {
            return false;
        }
    }

    private boolean transitionAfter(
            CountDownLatch start,
            UUID id,
            String nextStatus,
            String providerMessageId,
            int attempts,
            Instant deliveredAt)
            throws InterruptedException {
        start.await();
        return deliveries.transition(
                id, "PENDING", nextStatus, providerMessageId, attempts, deliveredAt);
    }

    private void assertInvalid(
            UUID accountId,
            UUID eventId,
            String templateKey,
            String language,
            String status,
            String providerMessageId,
            int attempts,
            Instant createdAt,
            Instant deliveredAt) {
        assertThatThrownBy(() -> new JdbcTemplate(dataSource).update("""
                        INSERT INTO minduel.notification_delivery
                            (id,account_id,event_id,template_key,language,status,
                             provider_message_id,attempts,created_at,delivered_at)
                        VALUES (?,?,?,?,?,?,?,?,?,?)
                        """,
                        UUID.randomUUID(),
                        accountId,
                        eventId,
                        templateKey,
                        language,
                        status,
                        providerMessageId,
                        attempts,
                        createdAt,
                        deliveredAt))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertAccount() {
        UUID accountId = UUID.randomUUID();
        new JdbcTemplate(dataSource)
                .update("INSERT INTO minduel.account (id, status) VALUES (?, 'ACTIVE')", accountId);
        return accountId;
    }

    private static NotificationDelivery delivery(UUID accountId, UUID id, UUID eventId) {
        return new NotificationDelivery(
                id, accountId, eventId, "match.found", "en", "PENDING", null, 0, CREATED, null);
    }

    private java.util.List<String> columnNames() {
        return new JdbcTemplate(dataSource).queryForList(
                """
                SELECT column_name
                  FROM information_schema.columns
                 WHERE table_schema='minduel' AND table_name='notification_delivery'
                """,
                String.class);
    }

    private static String explain(JdbcTemplate jdbc, String predicate) {
        return String.join(
                "\n",
                jdbc.queryForList(
                        "EXPLAIN SELECT * FROM minduel.notification_delivery " + predicate, String.class));
    }

    private static String migrationLocations() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path application = current.resolve("backend/application/src/main/resources/db/migration");
            Path identity = current.resolve("backend/identity/src/main/resources/db/migration");
            if (Files.isDirectory(application) && Files.isDirectory(identity)) {
                return "filesystem:" + application.toAbsolutePath().toString().replace('\\', '/')
                        + ",filesystem:" + identity.toAbsolutePath().toString().replace('\\', '/')
                        + ",classpath:db/migration";
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate prerequisite database migrations");
    }

    private static final Instant CREATED = Instant.parse("2026-07-18T12:00:00Z");
    private static final Instant DELIVERED = CREATED.plusSeconds(5);

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = NotificationDeliveryEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataNotificationDeliveryRepository.class)
    static class PersistenceTestConfiguration {}
}
