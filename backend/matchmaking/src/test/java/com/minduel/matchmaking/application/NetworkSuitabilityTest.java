package com.minduel.matchmaking.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.matchmaking.application.NetworkSuitability.MediaViability;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

final class NetworkSuitabilityTest {

    @Test
    void sameRegionAndHighMediaYieldsHighSuitability() {
        BigDecimal score = NetworkSuitability.compute(
                "eu-west", "eu-west", MediaViability.HIGH, MediaViability.HIGH);
        assertEquals(0, score.compareTo(bd("1.000000")));
    }

    @Test
    void differentRegionsLowerScoreButStillValid() {
        BigDecimal same = NetworkSuitability.compute(
                "global", "global", MediaViability.HIGH, MediaViability.HIGH);
        BigDecimal different = NetworkSuitability.compute(
                "eu-west", "us-east", MediaViability.HIGH, MediaViability.HIGH);
        assertTrue(different.compareTo(same) < 0);
        assertTrue(different.compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    void mediaViabilityUsesCoarseClassesOnly() {
        BigDecimal high = NetworkSuitability.compute(
                "global", "global", MediaViability.HIGH, MediaViability.HIGH);
        BigDecimal low = NetworkSuitability.compute(
                "global", "global", MediaViability.LOW, MediaViability.LOW);
        assertTrue(high.compareTo(low) > 0);
        assertEquals(MediaViability.MEDIUM, NetworkSuitability.parseMediaViability("medium"));
    }

    @Test
    void rejectsNationalityEthnicityOrExactLocationTokens() {
        assertThrows(
                IllegalArgumentException.class,
                () -> NetworkSuitability.compute(
                        "nationality-fr", "global", MediaViability.HIGH, MediaViability.HIGH));
        assertThrows(
                IllegalArgumentException.class,
                () -> NetworkSuitability.compute(
                        "ethnicity-x", "global", MediaViability.HIGH, MediaViability.HIGH));
        assertThrows(
                IllegalArgumentException.class,
                () -> NetworkSuitability.compute(
                        "gps-12.3", "global", MediaViability.HIGH, MediaViability.HIGH));
        assertThrows(
                IllegalArgumentException.class,
                () -> NetworkSuitability.compute(
                        "lat-48", "global", MediaViability.HIGH, MediaViability.HIGH));
    }

    @Test
    void apiHasNoProtectedAttributeParameters() {
        assertTrue(
                java.util.Arrays.stream(NetworkSuitability.class.getMethods())
                        .filter(m -> m.getDeclaringClass() == NetworkSuitability.class)
                        .noneMatch(m -> {
                            String n = m.getName().toLowerCase();
                            return n.contains("national")
                                    || n.contains("ethnic")
                                    || n.contains("location")
                                    || n.contains("gps");
                        }));
        // Only coarse region + media viability in compute signature.
        var compute = java.util.Arrays.stream(NetworkSuitability.class.getMethods())
                .filter(m -> m.getName().equals("compute") && m.getParameterCount() == 4)
                .findFirst()
                .orElseThrow();
        assertEquals(String.class, compute.getParameterTypes()[0]);
        assertEquals(String.class, compute.getParameterTypes()[1]);
        assertEquals(MediaViability.class, compute.getParameterTypes()[2]);
        assertEquals(MediaViability.class, compute.getParameterTypes()[3]);
    }

    @Test
    void sameCoarseRegionIsCaseInsensitive() {
        assertTrue(NetworkSuitability.sameCoarseRegion("EU-West", "eu-west"));
        assertFalse(NetworkSuitability.sameCoarseRegion("eu-west", "us-east"));
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }
}
