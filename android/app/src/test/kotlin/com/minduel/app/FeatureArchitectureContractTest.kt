package com.minduel.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path
import kotlin.io.path.readText

class FeatureArchitectureContractTest {
    @Test
    fun `application coordinator depends on use cases rather than network transports`() {
        val source = Path.of("src/main/kotlin/com/minduel/app/MinduelAppViewModel.kt").readText()
        assertFalse(source.contains("MinduelOnboardingBackend"))
        assertFalse(source.contains("MinduelUserBackend"))
        assertFalse(source.contains("GetOperationalStatusApi"))
        listOf(
            "IdentityUseCases",
            "AssessmentUseCases",
            "MatchingUseCases",
            "AccountUseCases",
            "StartupUseCases",
        ).forEach { assertTrue("Missing $it", source.contains(it)) }
    }

    @Test
    fun `data and application layers are explicit`() {
        val repositories = Path.of("src/main/kotlin/com/minduel/app/architecture/FeatureRepositories.kt").readText()
        val useCases = Path.of("src/main/kotlin/com/minduel/app/architecture/FeatureUseCases.kt").readText()
        assertTrue(repositories.contains("class ParticipantJourneyRepository"))
        assertTrue(repositories.contains("class ParticipantAccountRepository"))
        assertTrue(useCases.contains("class IdentityUseCases"))
        assertTrue(useCases.contains("class AssessmentUseCases"))
        assertTrue(useCases.contains("class MatchingUseCases"))
    }

    @Test
    fun `startup status check has a short bounded timeout`() {
        val source = Path.of("src/main/kotlin/com/minduel/app/MinduelAppViewModel.kt").readText()

        assertTrue(source.contains("withTimeout(STARTUP_STATUS_TIMEOUT_MILLIS)"))
        assertTrue(source.contains("STARTUP_STATUS_TIMEOUT_MILLIS = 5_000L"))
        assertTrue(source.contains("SystemClock.elapsedRealtime() - startupStartedAt"))
    }
}
