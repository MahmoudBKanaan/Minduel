package com.minduel.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

final class MavenWrapperContractTest {
    private static final Path PROJECT_ROOT = Path.of("").toAbsolutePath().normalize();
    private static final Path WRAPPER_DIR = PROJECT_ROOT.resolve(".mvn/wrapper");
    private static final String MAVEN_VERSION = "3.9.16";
    private static final String WRAPPER_VERSION = "3.3.4";
    private static final String WRAPPER_SHA256 = "4e2fbf6554bc8a4702cdfdd3bef464f423393d784ddbb037216320ce55d5e4e1";
    private static final String DISTRIBUTION_SHA256 =
            "5af3b743dd8b876b5c45da33b676251e5f1687712644abb4ee519ca56e1d89ce";

    @Test
    void wrapperFilesAndCrossPlatformLaunchersExist() {
        List.of(
                        PROJECT_ROOT.resolve("mvnw"),
                        PROJECT_ROOT.resolve("mvnw.cmd"),
                        WRAPPER_DIR.resolve("maven-wrapper.jar"),
                        WRAPPER_DIR.resolve("maven-wrapper.properties"),
                        WRAPPER_DIR.resolve("SHA256SUMS.txt"))
                .forEach(path -> assertTrue(Files.isRegularFile(path), () -> "Missing " + path));
    }

    @Test
    void wrapperAndMavenVersionsAreExactlyPinned() throws Exception {
        Properties properties = properties();

        assertEquals(WRAPPER_VERSION, properties.getProperty("wrapperVersion"));
        assertTrue(properties.getProperty("wrapperUrl").contains("/" + WRAPPER_VERSION + "/"));
        assertTrue(properties.getProperty("distributionUrl").contains("/" + MAVEN_VERSION + "/"));
        assertEquals("bin", properties.getProperty("distributionType"));
        properties.stringPropertyNames().stream().map(properties::getProperty).forEach(value -> {
            assertFalse(value.contains("SNAPSHOT"));
            assertFalse(value.contains("latest"));
            assertFalse(value.contains("+"));
        });
    }

    @Test
    void wrapperJarMatchesPropertiesAndCommittedChecksum() throws Exception {
        String actual = sha256(WRAPPER_DIR.resolve("maven-wrapper.jar"));
        String committed =
                Files.readString(WRAPPER_DIR.resolve("SHA256SUMS.txt")).trim().split("\\s+")[0];

        assertEquals(WRAPPER_SHA256, actual);
        assertEquals(WRAPPER_SHA256, properties().getProperty("wrapperSha256Sum"));
        assertEquals(WRAPPER_SHA256, committed);
    }

    @Test
    void mavenDistributionHasPinnedSha256() throws Exception {
        assertEquals(DISTRIBUTION_SHA256, properties().getProperty("distributionSha256Sum"));
    }

    private static Properties properties() throws Exception {
        Properties properties = new Properties();
        try (InputStream input = Files.newInputStream(WRAPPER_DIR.resolve("maven-wrapper.properties"))) {
            properties.load(input);
        }
        return properties;
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = Files.newInputStream(path)) {
            byte[] buffer = new byte[8192];
            for (int read; (read = input.read(buffer)) >= 0; ) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
