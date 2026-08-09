package com.minduel.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory

class ApplicationIdentityTest {
    @Test
    fun `production application has stable package and Hilt annotation`() {
        val source =
            Path
                .of(
                    "src/main/kotlin/com/minduel/app/MinduelApplication.kt",
                ).toFile()
                .readText()

        assertTrue(source.contains("package com.minduel.app"))
        assertTrue(source.contains("@HiltAndroidApp"))
        assertTrue(source.contains("class MinduelApplication : Application()"))
    }

    @Test
    fun `manifest registers MinduelApplication`() {
        val document =
            DocumentBuilderFactory
                .newInstance()
                .apply {
                    isNamespaceAware = true
                }.newDocumentBuilder()
                .parse(Path.of("src/main/AndroidManifest.xml").toFile())
        val application = document.getElementsByTagName("application").item(0)
        val androidNamespace = "http://schemas.android.com/apk/res/android"

        assertEquals(
            ".MinduelApplication",
            application.attributes.getNamedItemNS(androidNamespace, "name").nodeValue,
        )
    }
}
