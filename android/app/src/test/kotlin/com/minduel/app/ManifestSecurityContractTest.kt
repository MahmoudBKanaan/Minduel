package com.minduel.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.w3c.dom.Element
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory

class ManifestSecurityContractTest {
    private val androidNamespace = "http://schemas.android.com/apk/res/android"
    private val manifest =
        DocumentBuilderFactory
            .newInstance()
            .apply {
                isNamespaceAware = true
            }.newDocumentBuilder()
            .parse(Path.of("src/main/AndroidManifest.xml").toFile())

    @Test
    fun `permissions are limited to network and audio routing capabilities`() {
        val permissions =
            manifest
                .getElementsByTagName("uses-permission")
                .let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }
                .map { it.getAttributeNS(androidNamespace, "name") }

        assertEquals(
            listOf(
                "android.permission.INTERNET",
                "android.permission.RECORD_AUDIO",
                "android.permission.MODIFY_AUDIO_SETTINGS",
                "android.permission.BLUETOOTH",
                "android.permission.BLUETOOTH_CONNECT",
            ),
            permissions,
        )
        listOf("CAMERA", "LOCATION", "STORAGE", "READ_MEDIA", "MANAGE_EXTERNAL_STORAGE")
            .forEach { forbidden ->
                assertFalse("Manifest requests $forbidden", permissions.any { forbidden in it })
            }
    }

    @Test
    fun `only MainActivity is exported`() {
        val componentTags = listOf("activity", "activity-alias", "service", "receiver", "provider")
        val exported =
            componentTags.flatMap { tag ->
                val nodes = manifest.getElementsByTagName(tag)
                (0 until nodes.length)
                    .map { nodes.item(it) as Element }
                    .filter { it.getAttributeNS(androidNamespace, "exported") == "true" }
                    .map { it.getAttributeNS(androidNamespace, "name") }
            }

        assertEquals(listOf(".MainActivity"), exported)
    }

    @Test
    fun `MainActivity stays in portrait including on Android 16 large screens`() {
        val activities = manifest.getElementsByTagName("activity")
        val mainActivity =
            (0 until activities.length)
                .map { activities.item(it) as Element }
                .single { it.getAttributeNS(androidNamespace, "name") == ".MainActivity" }

        assertEquals("portrait", mainActivity.getAttributeNS(androidNamespace, "screenOrientation"))

        val properties = mainActivity.getElementsByTagName("property")
        val restrictedResizabilityOptOut =
            (0 until properties.length)
                .map { properties.item(it) as Element }
                .single {
                    it.getAttributeNS(androidNamespace, "name") ==
                        "android.window.PROPERTY_COMPAT_ALLOW_RESTRICTED_RESIZABILITY"
                }

        assertEquals("true", restrictedResizabilityOptOut.getAttributeNS(androidNamespace, "value"))
    }

    @Test
    fun `cleartext traffic is explicitly disabled`() {
        val application = manifest.getElementsByTagName("application").item(0) as Element

        assertEquals("false", application.getAttributeNS(androidNamespace, "usesCleartextTraffic"))
    }
}
