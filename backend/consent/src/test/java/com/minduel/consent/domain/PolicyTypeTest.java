package com.minduel.consent.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class PolicyTypeTest {

    @Test
    void definesKbPolicyCategories() {
        assertEquals(
                EnumSet.of(
                        PolicyType.TERMS,
                        PolicyType.PRIVACY,
                        PolicyType.COMMUNITY_RULES,
                        PolicyType.PROFILING,
                        PolicyType.MATCHING_USE,
                        PolicyType.OPTIONAL_ANALYTICS,
                        PolicyType.MARKETING),
                EnumSet.allOf(PolicyType.class));
    }

    @Test
    void mandatoryTypesIncludeAffinityProfilingAndMatching() {
        Set<PolicyType> mandatory = PolicyType.mandatoryTypes();
        assertEquals(
                EnumSet.of(
                        PolicyType.TERMS,
                        PolicyType.PRIVACY,
                        PolicyType.COMMUNITY_RULES,
                        PolicyType.PROFILING,
                        PolicyType.MATCHING_USE),
                EnumSet.copyOf(mandatory));
        assertTrue(PolicyType.TERMS.isMandatory());
        assertTrue(PolicyType.PRIVACY.isMandatory());
        assertTrue(PolicyType.COMMUNITY_RULES.isMandatory());
        assertFalse(PolicyType.OPTIONAL_ANALYTICS.isMandatory());
        assertTrue(PolicyType.MARKETING.isOptional());
        assertTrue(PolicyType.MATCHING_USE.isMandatory());
        assertTrue(PolicyType.PROFILING.isMandatory());
    }

    @Test
    void parseAcceptsCanonicalNamesAndPrivacyNoticeAlias() {
        assertEquals(PolicyType.TERMS, PolicyType.parse("TERMS"));
        assertEquals(PolicyType.PRIVACY, PolicyType.parse("privacy"));
        assertEquals(PolicyType.PRIVACY, PolicyType.parse("PRIVACY_NOTICE"));
        assertEquals(PolicyType.OPTIONAL_ANALYTICS, PolicyType.parse("OPTIONAL_ANALYTICS"));
        assertThrows(IllegalArgumentException.class, () -> PolicyType.parse("UNKNOWN"));
        assertTrue(PolicyType.tryParse("MARKETING").isPresent());
        assertTrue(PolicyType.tryParse("nope").isEmpty());
    }
}
