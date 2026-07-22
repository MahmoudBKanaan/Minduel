package com.minduel.core.common

import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android report reason strings for tickets 1384–1388.
 * Production activation requires Trust and Safety approval.
 */
public class ReportReasonLocalisationTest {
    @Test
    public fun harassmentEnglishAndArabic() {
        assertEquals("Harassment", value("values/strings.xml", "report_reason_harassment"))
        assertEquals("تحرش", value("values-ar/strings.xml", "report_reason_harassment"))
    }

    @Test
    public fun hateEnglishAndArabic() {
        assertEquals("Hate", value("values/strings.xml", "report_reason_hate"))
        assertEquals("كراهية", value("values-ar/strings.xml", "report_reason_hate"))
    }

    @Test
    public fun threatEnglishAndArabic() {
        assertEquals("Threat", value("values/strings.xml", "report_reason_threat"))
        assertEquals("تهديد", value("values-ar/strings.xml", "report_reason_threat"))
    }

    @Test
    public fun sexualContentEnglishAndArabic() {
        assertEquals("Sexual content", value("values/strings.xml", "report_reason_sexual_content"))
        assertEquals("محتوى جنسي", value("values-ar/strings.xml", "report_reason_sexual_content"))
    }

    @Test
    public fun personalDataEnglishAndArabic() {
        assertEquals("Personal data", value("values/strings.xml", "report_reason_personal_data"))
        assertEquals("بيانات شخصية", value("values-ar/strings.xml", "report_reason_personal_data"))
    }

    @Test
    public fun spamEnglishAndArabic() {
        assertEquals("Spam", value("values/strings.xml", "report_reason_spam"))
        assertEquals("رسائل مزعجة", value("values-ar/strings.xml", "report_reason_spam"))
    }

    @Test
    public fun impersonationEnglishAndArabic() {
        assertEquals("Impersonation", value("values/strings.xml", "report_reason_impersonation"))
        assertEquals("انتحال شخصية", value("values-ar/strings.xml", "report_reason_impersonation"))
    }

    @Test
    public fun selfHarmRiskEnglishAndArabic() {
        assertEquals("Self-harm risk", value("values/strings.xml", "report_reason_self_harm_risk"))
        assertEquals("خطر إيذاء النفس", value("values-ar/strings.xml", "report_reason_self_harm_risk"))
    }

    @Test
    public fun illegalActivityEnglishAndArabic() {
        assertEquals("Illegal activity", value("values/strings.xml", "report_reason_illegal_activity"))
        assertEquals("نشاط غير قانوني", value("values-ar/strings.xml", "report_reason_illegal_activity"))
    }

    @Test
    public fun otherEnglishAndArabic() {
        assertEquals("Other", value("values/strings.xml", "report_reason_other"))
        assertEquals("أخرى", value("values-ar/strings.xml", "report_reason_other"))
    }

    @Test
    public fun arabicAndEnglishDocumentPendingTrustAndSafetyApproval() {
        val en = Files.readString(resourcePath("values/strings.xml"))
        val ar = Files.readString(resourcePath("values-ar/strings.xml"))
        assertTrue(en.contains("PENDING_TRUST_AND_SAFETY_APPROVAL"))
        assertTrue(ar.contains("PENDING_TRUST_AND_SAFETY_APPROVAL"))
    }

    private fun value(relative: String, name: String): String {
        val document =
            DocumentBuilderFactory.newInstance()
                .newDocumentBuilder()
                .parse(resourcePath(relative).toFile())
        val nodes = document.getElementsByTagName("string")
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as org.w3c.dom.Element
            if (element.getAttribute("name") == name) {
                return element.textContent
            }
        }
        throw IllegalArgumentException("string resource not found: $name in $relative")
    }

    private fun resourcePath(relative: String): Path {
        var directory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        repeat(8) {
            val candidate = directory.resolve("src/main/res/$relative")
            if (Files.isRegularFile(candidate)) {
                return candidate
            }
            val moduleCandidate = directory.resolve("core-common/src/main/res/$relative")
            if (Files.isRegularFile(moduleCandidate)) {
                return moduleCandidate
            }
            val androidCandidate =
                directory.resolve("android/core-common/src/main/res/$relative")
            if (Files.isRegularFile(androidCandidate)) {
                return androidCandidate
            }
            directory = directory.parent ?: return@repeat
        }
        throw IllegalStateException("resource not found: $relative")
    }
}
