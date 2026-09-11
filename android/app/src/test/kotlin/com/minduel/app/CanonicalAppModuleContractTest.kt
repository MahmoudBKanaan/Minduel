package com.minduel.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readText

class CanonicalAppModuleContractTest {
    private val appDir = Path.of("").toAbsolutePath().normalize()
    private val androidRoot = requireNotNull(appDir.parent)

    @Test
    fun `app is a normal source module and no build script depends on app zip`() {
        assertTrue(Files.isDirectory(appDir.resolve("src/main")))
        assertTrue(Files.isRegularFile(appDir.resolve("build.gradle.kts")))
        assertFalse(Files.exists(androidRoot.resolve("app.zip")))

        Files.walk(androidRoot).use { paths ->
            val offenders =
                paths
                    .filter {
                        Files.isRegularFile(it) &&
                            it.fileName.toString() in setOf("build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts")
                    }.filter { it.readText().contains("app.zip", ignoreCase = true) }
                    .toList()
            assertTrue("Build logic still references app.zip: $offenders", offenders.isEmpty())
        }
    }

    @Test
    fun `local review and physical LAN variants declare all non-secret runtime endpoints`() {
        val build = appDir.resolve("build.gradle.kts").readText()
        listOf(
            "create(\"localReview\")",
            "create(\"localLanReview\")",
            "isDebuggable = true",
            "API_BASE_URL",
            "WEBSOCKET_URL",
            "LIVEKIT_SIGNAL_URL",
            "TURN_ICE_URLS",
            "ENABLE_NETWORK_LOGGING",
            "ENABLE_LIVE_AUDIO",
        ).forEach { expected -> assertTrue("Missing $expected", build.contains(expected)) }
        assertFalse(build.contains("TURN_PASSWORD"))
        assertFalse(build.contains("LIVEKIT_API_SECRET"))
        val lanNetworkConfig = appDir.resolve("src/localLanReview/res/xml/network_security_config.xml")
        assertTrue(Files.isRegularFile(lanNetworkConfig))
        assertTrue(lanNetworkConfig.readText().contains("<debug-overrides>"))
    }

    @Test
    fun `ordinary debug assembly restores physical-device backend tunnels`() {
        val build = appDir.resolve("build.gradle.kts").readText()
        val repairScript = androidRoot.parent.resolve("repair-android-backend-connection.ps1")

        assertTrue(build.contains("repairAndroidBackendConnection"))
        assertTrue(build.contains("finalizedBy(repairAndroidBackendConnection)"))
        assertTrue(build.contains("it.name.endsWith(\"Debug\")"))
        assertTrue(Files.isRegularFile(repairScript))

        val repairSource = repairScript.readText()
        listOf("tcp:8088", "tcp:7880", "tcp:8443").forEach { tunnel ->
            assertTrue("Missing $tunnel from USB repair script", repairSource.contains(tunnel))
        }
    }
}
