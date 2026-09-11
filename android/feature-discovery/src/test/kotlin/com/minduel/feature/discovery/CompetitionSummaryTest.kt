package com.minduel.feature.discovery
import com.minduel.core.model.ContentLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class CompetitionSummaryTest {
    @Test fun invariantHolds() {
        assertEquals(ContentLanguage.ARABIC, CompetitionSummary("c-v1", ContentLanguage.ARABIC, true, "GENERAL").language)
    }
}
