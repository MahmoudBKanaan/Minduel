package com.minduel.app

import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.w3c.dom.Element

class ManifestSecurityContractTest {
    private val androidNamespace = "http://schemas.android.com/apk/res/android"
    private val manifest = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(Path.of("src/main/AndroidManifest.xml").toFile())

    @Test
    fun `record audio is the only requested dangerous capability`() {
        val permissions = manifest.getElementsByTagName("uses-permission")
            .let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }
            .map { it.getAttributeNS(androidNamespace, "name") }

        assertEquals(listOf("android.permission.RECORD_AUDIO"), permissions)
        listOf("CAMERA", "LOCATION", "STORAGE", "READ_MEDIA", "MANAGE_EXTERNAL_STORAGE")
            .forEach { forbidden ->
                assertFalse("Manifest requests $forbidden", permissions.any { forbidden in it })
            }
    }

    @Test
    fun `only MainActivity is exported`() {
        val componentTags = listOf("activity", "activity-alias", "service", "receiver", "provider")
        val exported = componentTags.flatMap { tag ->
            val nodes = manifest.getElementsByTagName(tag)
            (0 until nodes.length)
                .map { nodes.item(it) as Element }
                .filter { it.getAttributeNS(androidNamespace, "exported") == "true" }
                .map { it.getAttributeNS(androidNamespace, "name") }
        }

        assertEquals(listOf(".MainActivity"), exported)
    }

    @Test
    fun `cleartext traffic is explicitly disabled`() {
        val application = manifest.getElementsByTagName("application").item(0) as Element

        assertEquals("false", application.getAttributeNS(androidNamespace, "usesCleartextTraffic"))
    }
}
