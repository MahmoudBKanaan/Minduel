package com.minduel.identity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Contract: identity module tests use real PostgreSQL (Testcontainers) and mocked provider
 * cryptography; dependency and secret scan entry points are declared for the backend (KB quality /
 * source validation). Does not execute Testcontainers, suites, or scanners.
 */
final class IdentityPostgresAndSecurityScanContractTest {

    private static final Path MODULE_ROOT = Path.of("").toAbsolutePath().normalize();

    @Test
    void identityPomDeclaresPostgresqlAndTestcontainers() throws IOException {
        String pom = Files.readString(MODULE_ROOT.resolve("pom.xml"), StandardCharsets.UTF_8);
        assertTrue(pom.contains("postgresql"));
        assertTrue(pom.contains("testcontainers-postgresql") || pom.contains("testcontainers"));
        assertTrue(pom.contains("testcontainers-junit-jupiter") || pom.contains("junit-jupiter"));
        assertTrue(pom.contains("flyway"));
    }

    @Test
    void repositoryIntegrationTestsUseRealPostgresqlContainer() throws IOException {
        Path persistenceTests =
                MODULE_ROOT.resolve("src/test/java/com/minduel/identity/infrastructure/persistence");
        assertTrue(Files.isDirectory(persistenceTests));
        boolean foundContainer = false;
        boolean foundPostgresImage = false;
        try (Stream<Path> files = Files.walk(persistenceTests)) {
            List<Path> repoTests = files
                    .filter(p -> p.getFileName().toString().endsWith("RepositoryTest.java"))
                    .toList();
            for (Path file : repoTests) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                if (text.contains("PostgreSQLContainer")) {
                    foundContainer = true;
                }
                if (text.contains("pgvector") || text.contains("postgres")) {
                    foundPostgresImage = true;
                }
            }
            assertFalse(repoTests.isEmpty(), "expected identity repository tests");
        }
        assertTrue(foundContainer, "at least one repository test must use PostgreSQLContainer");
        assertTrue(foundPostgresImage, "repository tests must pin a PostgreSQL-compatible image");
    }

    @Test
    void providerCryptographyIsMockedInUnitTests() throws IOException {
        Path google = MODULE_ROOT.resolve(
                "src/test/java/com/minduel/identity/infrastructure/provider/GoogleIdentityVerifierTest.java");
        Path passkey = MODULE_ROOT.resolve(
                "src/test/java/com/minduel/identity/infrastructure/provider/PasskeyVerifierTest.java");
        // Root package duplicates may exist; accept either path.
        if (!Files.isRegularFile(google)) {
            google = MODULE_ROOT.resolve("src/test/java/com/minduel/identity/GoogleIdentityVerifierTest.java");
        }
        if (!Files.isRegularFile(passkey)) {
            passkey = MODULE_ROOT.resolve("src/test/java/com/minduel/identity/PasskeyVerifierTest.java");
        }
        assertTrue(Files.isRegularFile(google), "GoogleIdentityVerifierTest must exist");
        assertTrue(Files.isRegularFile(passkey), "PasskeyVerifierTest must exist");

        String googleText = Files.readString(google, StandardCharsets.UTF_8);
        assertTrue(
                googleText.contains("KeyPair") || googleText.contains("PublicKey") || googleText.contains("kid"),
                "Google verifier tests must inject local/mocked keys, not live Google JWKS");
        assertFalse(
                googleText.contains("https://www.googleapis.com/oauth2/v3/certs"),
                "must not hard-code live Google certs URL fetches in unit tests");

        String passkeyText = Files.readString(passkey, StandardCharsets.UTF_8);
        assertTrue(
                passkeyText.contains("KeyPair")
                        || passkeyText.contains("Signature")
                        || passkeyText.contains("challenge")
                        || passkeyText.contains("PublicKey"),
                "Passkey verifier tests must use local crypto material");
    }

    @Test
    void dependencyAndSecretScanEntryPointsExist() throws IOException {
        Path backendRoot = MODULE_ROOT.getParent();
        Path monorepoRoot = backendRoot != null ? backendRoot.getParent() : null;
        assertTrue(monorepoRoot != null && Files.isDirectory(monorepoRoot), "minduel monorepo root");

        Path scanAllSh = monorepoRoot.resolve("scripts/scan-all.sh");
        Path scanAllPs1 = monorepoRoot.resolve("scripts/scan-all.ps1");
        Path runPy = monorepoRoot.resolve("scripts/run.py");
        assertTrue(Files.isRegularFile(scanAllSh) || Files.isRegularFile(scanAllPs1));
        assertTrue(Files.isRegularFile(runPy));

        String run = Files.readString(runPy, StandardCharsets.UTF_8);
        assertTrue(run.contains("scan-all"), "run.py must define scan-all plan");
        assertTrue(
                run.contains("dependencyCheck")
                        || run.contains("dependency")
                        || run.contains("scan_prohibited"),
                "scan-all must include dependency / prohibited-component scanning");

        Path parentPom = backendRoot.resolve("pom.xml");
        String parent = Files.readString(parentPom, StandardCharsets.UTF_8);
        // Backend static security baseline: enforcer + spotbugs act as dependency/SAST gates
        // alongside scripts/scan-all (secret/prohibited component scan).
        assertTrue(parent.contains("maven-enforcer-plugin") || parent.contains("enforcer"));
        assertTrue(parent.contains("spotbugs") || parent.contains("forbiddenapis"));

        Path prohibited =
                monorepoRoot.resolve("tools/policy/scan_prohibited_components.py");
        assertTrue(
                Files.isRegularFile(prohibited),
                "prohibited-component (secret/policy) scan script must exist");
    }

    @Test
    void identityModuleHasFlywayMigrationsForPostgresSchema() throws IOException {
        Path migrations = MODULE_ROOT.resolve("src/main/resources/db/migration");
        assertTrue(Files.isDirectory(migrations));
        try (Stream<Path> files = Files.list(migrations)) {
            long sqlCount = files.filter(p -> p.getFileName().toString().endsWith(".sql")).count();
            assertTrue(sqlCount >= 5, "identity migrations for account/session stack expected");
        }
    }
}
