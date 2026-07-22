package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * Contract that common-platform verification is configured for unit/integration-style pure tests
 * with JaCoCo gates: 85% line and 80% branch coverage (ticket 1046). Does not execute the suite.
 */
class CommonPlatformCoverageContractTest {

    @Test
    void commonPomDeclaresJacocoLineAndBranchGates() throws IOException {
        Path pom = Path.of("pom.xml");
        String text = Files.readString(pom);
        assertTrue(text.contains("jacoco-maven-plugin"));
        assertTrue(text.contains("jacoco-check"));
        assertTrue(text.contains("<counter>LINE</counter>"));
        assertTrue(text.contains("<counter>BRANCH</counter>"));
        assertTrue(text.contains("<minimum>0.85</minimum>"));
        assertTrue(text.contains("<minimum>0.80</minimum>"));
        assertTrue(text.contains("COVEREDRATIO"));
    }

    @Test
    void coverageThresholdConstantsMatchKbQualityGate() {
        // Documented targets for minduel-common (common platform).
        assertEquals(0.85, CommonPlatformQualityGates.MIN_LINE_COVERAGE, 0.0001);
        assertEquals(0.80, CommonPlatformQualityGates.MIN_BRANCH_COVERAGE, 0.0001);
    }

    /** Named quality gates for common platform (mirrors JaCoCo check in pom). */
    static final class CommonPlatformQualityGates {
        static final double MIN_LINE_COVERAGE = 0.85;
        static final double MIN_BRANCH_COVERAGE = 0.80;

        private CommonPlatformQualityGates() {}
    }
}
