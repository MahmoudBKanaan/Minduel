package com.minduel.feature.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssessmentYesNoPromptsTest {
    @Test fun every_source_item_has_a_distinct_binary_prompt() {
        val prompts = (1..128).map { requireNotNull(AssessmentYesNoPrompts.wording(AssessmentYesNoPrompts.VERSION_ID, it)) }
        assertEquals(128, prompts.distinct().size)
        assertTrue(prompts.all { it.endsWith("?") && it.length < 180 })
    }

    @Test fun unrelated_versions_and_invalid_ordinals_never_receive_rewrites() {
        assertNull(AssessmentYesNoPrompts.wording(null, 1))
        assertNull(AssessmentYesNoPrompts.wording("future-pack", 1))
        assertNull(AssessmentYesNoPrompts.wording(AssessmentYesNoPrompts.VERSION_ID, 0))
        assertNull(AssessmentYesNoPrompts.wording(AssessmentYesNoPrompts.VERSION_ID, 129))
    }

    @Test fun opposite_scoring_keys_keep_yes_aligned_to_source_option_b() {
        // Item 1: B = quiet exchange (minus); item 2: B = other people (plus).
        assertEquals("At a gathering of unfamiliar people, do you prefer one quiet exchange to starting several conversations?",
            AssessmentYesNoPrompts.wording(AssessmentYesNoPrompts.VERSION_ID, 1))
        assertEquals("After a demanding day, does meeting or calling people restore you more than spending time alone?",
            AssessmentYesNoPrompts.wording(AssessmentYesNoPrompts.VERSION_ID, 2))
    }
}
