package com.minduel.buildlogic

import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class DependencyVerificationContractTest {
    private val namespace = "https://schema.gradle.org/dependency-verification"
    private val document = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
    }.newDocumentBuilder().parse(Path.of("../gradle/verification-metadata.xml").toFile())

    @Test
    fun `strict checksum metadata verification remains enabled`() {
        assertEquals("true", elements("verify-metadata").single().textContent.trim())
        assertEquals("false", elements("verify-signatures").single().textContent.trim())
    }

    @Test
    fun `verification metadata contains resolved components and artifacts`() {
        assertTrue("Verification metadata must not be an empty placeholder", elements("component").isNotEmpty())
        assertTrue("Verification metadata must contain artifacts", elements("artifact").isNotEmpty())
    }

    @Test
    fun `every resolved artifact has a valid SHA-256 checksum`() {
        val artifacts = elements("artifact")
        val artifactsWithoutChecksum = artifacts.filter { artifact ->
            artifact.getElementsByTagNameNS(namespace, "sha256").length == 0
        }
        val invalidChecksums = elements("sha256").map { checksum ->
            checksum.getAttribute("value")
        }.filterNot { it.matches(Regex("[0-9a-f]{64}")) }

        assertTrue("Artifacts without SHA-256: $artifactsWithoutChecksum", artifactsWithoutChecksum.isEmpty())
        assertTrue("Invalid SHA-256 values: $invalidChecksums", invalidChecksums.isEmpty())
    }

    private fun elements(localName: String): List<Element> =
        document.getElementsByTagNameNS(namespace, localName).let { nodes ->
            (0 until nodes.length).map { nodes.item(it) as Element }
        }
}
