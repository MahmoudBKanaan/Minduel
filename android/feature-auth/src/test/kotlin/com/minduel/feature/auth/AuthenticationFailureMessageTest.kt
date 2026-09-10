package com.minduel.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory

class AuthenticationFailureMessageTest {
    @Test fun eachAuthenticationPageUsesItsOwnCredentialFailureMessage() {
        assertEquals(R.string.auth_login_failed, AuthenticationFailureMessage.forMode(AuthenticationMode.LOGIN))
        assertEquals(R.string.auth_registration_failed, AuthenticationFailureMessage.forMode(AuthenticationMode.STARTER))
        assertEquals(R.string.auth_recovery_failed, AuthenticationFailureMessage.forMode(AuthenticationMode.RECOVERY))
    }

    @Test fun englishMessagesAreContextualWithoutRevealingWhetherAnAccountExists() {
        val login = value("values/strings.xml", "auth_login_failed")
        val registration = value("values/strings.xml", "auth_registration_failed")
        val recovery = value("values/strings.xml", "auth_recovery_failed")

        assertEquals("The email or password is incorrect. Try again or reset your password.", login)
        assertEquals(
            "Unable to create the account. Check the verification code, or use Login if you already have an account.",
            registration,
        )
        assertEquals("Unable to reset the password. Request a new verification code and try again.", recovery)
        assertFalse(login.contains("account exists", ignoreCase = true))
        assertFalse(recovery.contains("account exists", ignoreCase = true))
    }

    @Test fun arabicMessagesCoverTheSameThreeActions() {
        val login = value("values-ar/strings.xml", "auth_login_failed")
        val registration = value("values-ar/strings.xml", "auth_registration_failed")
        val recovery = value("values-ar/strings.xml", "auth_recovery_failed")

        assertEquals("البريد الإلكتروني أو كلمة المرور غير صحيحة. حاول مجددًا أو أعد تعيين كلمة المرور.", login)
        assertEquals("تعذر إنشاء الحساب. تحقق من رمز التحقق، أو استخدم تسجيل الدخول إذا كان لديك حساب.", registration)
        assertEquals("تعذر إعادة تعيين كلمة المرور. اطلب رمز تحقق جديدًا وحاول مجددًا.", recovery)
    }

    @Test fun transportServiceVersionAndUnexpectedFailuresHaveDistinctMessages() {
        assertEquals(
            "Unable to reach the account service. Please check your connection and try again.",
            value("values/strings.xml", "auth_network_failed"),
        )
        assertEquals(
            "The account service is temporarily unavailable. Please try again later.",
            value("values/strings.xml", "auth_service_unavailable"),
        )
        assertEquals("Update Minduel to continue.", value("values/strings.xml", "auth_update_required"))
        assertEquals(
            "Something went wrong while completing authentication. Please try again.",
            value("values/strings.xml", "auth_unexpected_failed"),
        )
        assertEquals(
            "تعذر الاتصال بخدمة الحسابات. تحقق من اتصالك وحاول مجددًا.",
            value("values-ar/strings.xml", "auth_network_failed"),
        )
        assertEquals(
            "خدمة الحسابات غير متاحة مؤقتًا. حاول مرة أخرى لاحقًا.",
            value("values-ar/strings.xml", "auth_service_unavailable"),
        )
        assertEquals("حدّث مايندول للمتابعة.", value("values-ar/strings.xml", "auth_update_required"))
        assertEquals(
            "حدث خطأ أثناء إكمال المصادقة. حاول مجددًا.",
            value("values-ar/strings.xml", "auth_unexpected_failed"),
        )
    }

    private fun value(
        relative: String,
        name: String,
    ): String {
        val file =
            Path
                .of(System.getProperty("user.dir"))
                .toAbsolutePath()
                .resolve("src/main/res")
                .resolve(relative)
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val document = Files.newInputStream(file).use { factory.newDocumentBuilder().parse(it) }
        val strings = document.getElementsByTagName("string")
        for (index in 0 until strings.length) {
            val element = strings.item(index)
            if (element.attributes.getNamedItem("name").nodeValue == name) return element.textContent
        }
        throw AssertionError("Missing Android string $name")
    }
}
