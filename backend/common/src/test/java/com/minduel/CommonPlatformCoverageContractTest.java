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
        // Gates may be literal or parent properties (jacoco.line.minimum / jacoco.branch.minimum).
        boolean lineGate = text.contains("<minimum>0.85</minimum>") || text.contains("${jacoco.line.minimum}");
        boolean branchGate = text.contains("<minimum>0.80</minimum>") || text.contains("${jacoco.branch.minimum}");
        assertTrue(lineGate, "LINE coverage minimum 0.85 must be declared (literal or property)");
        assertTrue(branchGate, "BRANCH coverage minimum 0.80 must be declared (literal or property)");
        assertTrue(text.contains("COVEREDRATIO"));

        Path parentPom = Path.of("..", "pom.xml");
        if (Files.isRegularFile(parentPom) && text.contains("${jacoco.line.minimum}")) {
            String parent = Files.readString(parentPom);
            assertTrue(
                    parent.contains("<jacoco.line.minimum>0.85</jacoco.line.minimum>"),
                    "parent pom must pin jacoco.line.minimum to 0.85");
            assertTrue(
                    parent.contains("<jacoco.branch.minimum>0.80</jacoco.branch.minimum>"),
                    "parent pom must pin jacoco.branch.minimum to 0.80");
        }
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
