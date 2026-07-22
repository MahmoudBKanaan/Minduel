package com.minduel.core.common

import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

public class AuthRequiredLocalisationTest {
    @Test public fun englishAndArabicMessagesAreNeutralAndDoNotEmbedCorrelationData(): Unit {
        val english = value("values/strings.xml", "error_auth_required")
        val arabic = value("values-ar/strings.xml", "error_auth_required")
        assertEquals("Please sign in to continue.", english)
        assertEquals("يرجى تسجيل الدخول للمتابعة.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("correlation", ignoreCase = true))
            assertFalse(it.contains("account", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
        }
    }

    @Test public fun accountEligibilityMessagesRevealNoReasonStateOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_account_not_eligible")
        val arabic = value("values-ar/strings.xml", "error_account_not_eligible")
        assertEquals("This action is not available.", english)
        assertEquals("هذا الإجراء غير متاح.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("age", ignoreCase = true))
            assertFalse(it.contains("consent", ignoreCase = true))
            assertFalse(it.contains("status", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun objectForbiddenMessagesRevealNoOwnershipStateOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_object_forbidden")
        val arabic = value("values-ar/strings.xml", "error_object_forbidden")
        assertEquals("This item is not available.", english)
        assertEquals("هذا العنصر غير متاح.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("owner", ignoreCase = true))
            assertFalse(it.contains("exists", ignoreCase = true))
            assertFalse(it.contains("state", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun validationMessagesRevealNoSubmittedValueOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_validation_failed")
        val arabic = value("values-ar/strings.xml", "error_validation_failed")
        assertEquals("Check the entered information and try again.", english)
        assertEquals("تحقق من المعلومات المدخلة وحاول مرة أخرى.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("value", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("limit", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun payloadSizeMessagesRevealNoLimitOrSubmittedContent(): Unit {
        val english = value("values/strings.xml", "error_payload_too_large")
        val arabic = value("values-ar/strings.xml", "error_payload_too_large")
        assertEquals("The submitted content is too large.", english)
        assertEquals("المحتوى المرسل كبير جدًا.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("byte", ignoreCase = true))
            assertFalse(it.contains("limit", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun unsupportedMediaMessagesRevealNoAllowListOrDetectionDetails(): Unit {
        val english = value("values/strings.xml", "error_unsupported_media_type")
        val arabic = value("values-ar/strings.xml", "error_unsupported_media_type")
        assertEquals("This content format is not supported.", english)
        assertEquals("تنسيق هذا المحتوى غير مدعوم.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("allowed", ignoreCase = true))
            assertFalse(it.contains("detected", ignoreCase = true))
            assertFalse(it.contains("header", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun rateLimitMessagesRevealNoCounterWindowOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_rate_limited")
        val arabic = value("values-ar/strings.xml", "error_rate_limited")
        assertEquals("Please wait and try again.", english)
        assertEquals("يرجى الانتظار والمحاولة مرة أخرى.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("count", ignoreCase = true))
            assertFalse(it.contains("window", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("limit", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun queueConflictMessagesRevealNoActiveObjectOrPartition(): Unit {
        val english = value("values/strings.xml", "error_queue_conflict")
        val arabic = value("values-ar/strings.xml", "error_queue_conflict")
        assertEquals("This request cannot be completed right now.", english)
        assertEquals("لا يمكن إكمال هذا الطلب الآن.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("queue", ignoreCase = true))
            assertFalse(it.contains("battle", ignoreCase = true))
            assertFalse(it.contains("reservation", ignoreCase = true))
            assertFalse(it.contains("partition", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun queueEligibilityMessagesRevealNoFailedRequirementOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_queue_not_eligible")
        val arabic = value("values-ar/strings.xml", "error_queue_not_eligible")
        assertEquals("Matching is not available right now.", english)
        assertEquals("المطابقة غير متاحة الآن.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("age", ignoreCase = true))
            assertFalse(it.contains("consent", ignoreCase = true))
            assertFalse(it.contains("microphone", ignoreCase = true))
            assertFalse(it.contains("requirement", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun expiredMatchMessagesRevealNoLeaseOrOpponentDetails(): Unit {
        val english = value("values/strings.xml", "error_match_reservation_expired")
        val arabic = value("values-ar/strings.xml", "error_match_reservation_expired")
        assertEquals("This match is no longer available.", english)
        assertEquals("هذه المطابقة لم تعد متاحة.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("lease", ignoreCase = true))
            assertFalse(it.contains("expires", ignoreCase = true))
            assertFalse(it.contains("opponent", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun battleStateMessagesRevealNoStateSequenceOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_battle_state_conflict")
        val arabic = value("values-ar/strings.xml", "error_battle_state_conflict")
        assertEquals("This action is not available at this stage.", english)
        assertEquals("هذا الإجراء غير متاح في هذه المرحلة.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("state", ignoreCase = true))
            assertFalse(it.contains("sequence", ignoreCase = true))
            assertFalse(it.contains("round", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun staleSequenceMessagesRevealNoSequenceOrHistory(): Unit {
        val english = value("values/strings.xml", "error_stale_sequence")
        val arabic = value("values-ar/strings.xml", "error_stale_sequence")
        assertEquals("The latest information is being restored. Try again.", english)
        assertEquals("تجري استعادة أحدث المعلومات. حاول مرة أخرى.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("sequence", ignoreCase = true))
            assertFalse(it.contains("expected", ignoreCase = true))
            assertFalse(it.contains("actual", ignoreCase = true))
            assertFalse(it.contains("history", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun duplicateCommandMessagesRevealNoRequestOrIdempotencyData(): Unit {
        val english = value("values/strings.xml", "error_duplicate_command")
        val arabic = value("values-ar/strings.xml", "error_duplicate_command")
        assertEquals("Your previous request was already completed.", english)
        assertEquals("تم إكمال طلبك السابق بالفعل.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("key", ignoreCase = true))
            assertFalse(it.contains("hash", ignoreCase = true))
            assertFalse(it.contains("payload", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun scoreRangeMessagesRevealNoValueRangeOrOpponentData(): Unit {
        val english = value("values/strings.xml", "error_score_out_of_range")
        val arabic = value("values-ar/strings.xml", "error_score_out_of_range")
        assertEquals("Enter a valid score.", english)
        assertEquals("أدخل درجة صالحة.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("0"))
            assertFalse(it.contains("10"))
            assertFalse(it.contains("opponent", ignoreCase = true))
            assertFalse(it.contains("submitted", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun scoreAlreadySubmittedMessagesRevealNoScoreRecipientOrRound(): Unit {
        val english = value("values/strings.xml", "error_score_already_submitted")
        val arabic = value("values-ar/strings.xml", "error_score_already_submitted")
        assertEquals("This score response was already completed.", english)
        assertEquals("تم إكمال استجابة الدرجة بالفعل.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("value", ignoreCase = true))
            assertFalse(it.contains("opponent", ignoreCase = true))
            assertFalse(it.contains("round", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun fairnessAlreadySubmittedMessagesRevealNoResponseOrStrikeData(): Unit {
        val english = value("values/strings.xml", "error_fairness_already_submitted")
        val arabic = value("values-ar/strings.xml", "error_fairness_already_submitted")
        assertEquals("This response was already completed.", english)
        assertEquals("تم إكمال هذه الاستجابة بالفعل.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("fair", ignoreCase = true))
            assertFalse(it.contains("unfair", ignoreCase = true))
            assertFalse(it.contains("strike", ignoreCase = true))
            assertFalse(it.contains("score", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun inactiveContentMessagesRevealNoVersionOrLifecycleDetails(): Unit {
        val english = value("values/strings.xml", "error_content_not_active")
        val arabic = value("values-ar/strings.xml", "error_content_not_active")
        assertEquals("This content is currently unavailable.", english)
        assertEquals("هذا المحتوى غير متاح حاليًا.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("version", ignoreCase = true))
            assertFalse(it.contains("state", ignoreCase = true))
            assertFalse(it.contains("activation", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun dependencyMessagesRevealNoServiceTopologyOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_dependency_unavailable")
        val arabic = value("values-ar/strings.xml", "error_dependency_unavailable")
        assertEquals("The service is temporarily unavailable. Try again.", english)
        assertEquals("الخدمة غير متاحة مؤقتًا. حاول مرة أخرى.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("database", ignoreCase = true))
            assertFalse(it.contains("redis", ignoreCase = true))
            assertFalse(it.contains("host", ignoreCase = true))
            assertFalse(it.contains("port", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun maintenanceMessagesRevealNoScheduleFlagOrDeploymentDetails(): Unit {
        val english = value("values/strings.xml", "error_maintenance_mode")
        val arabic = value("values-ar/strings.xml", "error_maintenance_mode")
        assertEquals("This feature is temporarily unavailable. Try again later.", english)
        assertEquals("هذه الميزة غير متاحة مؤقتًا. حاول مرة أخرى لاحقًا.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("flag", ignoreCase = true))
            assertFalse(it.contains("deployment", ignoreCase = true))
            assertFalse(it.contains("schedule", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun unsupportedLanguageMessagesRevealNoSubmittedLocaleOrFallback(): Unit {
        val english = value("values/strings.xml", "error_language_unsupported")
        val arabic = value("values-ar/strings.xml", "error_language_unsupported")
        assertEquals("Choose a supported language.", english)
        assertEquals("اختر لغة مدعومة.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("locale", ignoreCase = true))
            assertFalse(it.contains("submitted", ignoreCase = true))
            assertFalse(it.contains("fallback", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun aliasMessagesRevealNoSubmittedTextRuleOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_alias_invalid")
        val arabic = value("values-ar/strings.xml", "error_alias_invalid")
        assertEquals("Choose a different alias.", english)
        assertEquals("اختر اسمًا مستعارًا مختلفًا.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("submitted", ignoreCase = true))
            assertFalse(it.contains("matched", ignoreCase = true))
            assertFalse(it.contains("rule", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun profileTextMessagesRevealNoSubmittedContentRuleOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_profile_text_invalid")
        val arabic = value("values-ar/strings.xml", "error_profile_text_invalid")
        assertEquals("Review your profile text and try again.", english)
        assertEquals("راجع نص الملف الشخصي وحاول مرة أخرى.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("submitted", ignoreCase = true))
            assertFalse(it.contains("matched", ignoreCase = true))
            assertFalse(it.contains("rule", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun emailMessagesRevealNoAddressDomainOrParserDetails(): Unit {
        val english = value("values/strings.xml", "error_email_invalid")
        val arabic = value("values-ar/strings.xml", "error_email_invalid")
        assertEquals("Enter a valid email address.", english)
        assertEquals("أدخل عنوان بريد إلكتروني صالحًا.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("@"))
            assertFalse(it.contains("domain", ignoreCase = true))
            assertFalse(it.contains("parser", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun assessmentItemMessagesRevealNoItemVersionOrAnswerData(): Unit {
        val english = value("values/strings.xml", "error_assessment_item_invalid")
        val arabic = value("values-ar/strings.xml", "error_assessment_item_invalid")
        assertEquals("This assessment item is unavailable.", english)
        assertEquals("عنصر التقييم هذا غير متاح.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("version", ignoreCase = true))
            assertFalse(it.contains("identifier", ignoreCase = true))
            assertFalse(it.contains("answer", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun assessmentAnswerMessagesRevealNoSubmittedOrApprovedOptionValues(): Unit {
        val english = value("values/strings.xml", "error_assessment_answer_invalid")
        val arabic = value("values-ar/strings.xml", "error_assessment_answer_invalid")
        assertEquals("Choose one of the available answers.", english)
        assertEquals("اختر إحدى الإجابات المتاحة.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("-1"))
            assertFalse(it.contains("1"))
            assertFalse(it.contains("submitted", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun competitionMessagesRevealNoIdentifierVersionOrLifecycleDetails(): Unit {
        val english = value("values/strings.xml", "error_competition_invalid")
        val arabic = value("values-ar/strings.xml", "error_competition_invalid")
        assertEquals("Choose an available competition.", english)
        assertEquals("اختر منافسة متاحة.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("identifier", ignoreCase = true))
            assertFalse(it.contains("version", ignoreCase = true))
            assertFalse(it.contains("state", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun searchMessagesRevealNoQueryMatchOrLimitDetails(): Unit {
        val english = value("values/strings.xml", "error_search_invalid")
        val arabic = value("values-ar/strings.xml", "error_search_invalid")
        assertEquals("Review your search and try again.", english)
        assertEquals("راجع البحث وحاول مرة أخرى.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("query", ignoreCase = true))
            assertFalse(it.contains("match", ignoreCase = true))
            assertFalse(it.contains("limit", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun fairnessMessagesRevealNoValueScoreStrikeOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_fairness_invalid")
        val arabic = value("values-ar/strings.xml", "error_fairness_invalid")
        assertEquals("Choose an available response.", english)
        assertEquals("اختر استجابة متاحة.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("fair", ignoreCase = true))
            assertFalse(it.contains("unfair", ignoreCase = true))
            assertFalse(it.contains("score", ignoreCase = true))
            assertFalse(it.contains("strike", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun reportReasonMessagesRevealNoTaxonomyValueOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_report_reason_invalid")
        val arabic = value("values-ar/strings.xml", "error_report_reason_invalid")
        assertEquals("Choose an available report reason.", english)
        assertEquals("اختر سببًا متاحًا للبلاغ.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("taxonomy", ignoreCase = true))
            assertFalse(it.contains("submitted", ignoreCase = true))
            assertFalse(it.contains("code", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun reportNoteMessagesRevealNoTextLengthOrLimit(): Unit {
        val english = value("values/strings.xml", "error_report_note_invalid")
        val arabic = value("values-ar/strings.xml", "error_report_note_invalid")
        assertEquals("Review the report note and try again.", english)
        assertEquals("راجع ملاحظة البلاغ وحاول مرة أخرى.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("length", ignoreCase = true))
            assertFalse(it.contains("limit", ignoreCase = true))
            assertFalse(it.contains("matched", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun commandIdMessagesRevealNoIdentifierValueOrParserDetails(): Unit {
        val english = value("values/strings.xml", "error_command_id_invalid")
        val arabic = value("values-ar/strings.xml", "error_command_id_invalid")
        assertEquals("The request identifier is invalid.", english)
        assertEquals("معرّف الطلب غير صالح.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("uuid", ignoreCase = true))
            assertFalse(it.contains("version", ignoreCase = true))
            assertFalse(it.contains("parser", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun sequenceMessagesRevealNoValueWindowOrThreshold(): Unit {
        val english = value("values/strings.xml", "error_sequence_invalid")
        val arabic = value("values-ar/strings.xml", "error_sequence_invalid")
        assertEquals("Refresh and try the request again.", english)
        assertEquals("حدّث الصفحة وحاول تنفيذ الطلب مرة أخرى.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("sequence", ignoreCase = true))
            assertFalse(it.contains("window", ignoreCase = true))
            assertFalse(it.contains("minimum", ignoreCase = true))
            assertFalse(it.contains("maximum", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun pushTokenMessagesRevealNoTokenDeviceOrProviderDetails(): Unit {
        val english = value("values/strings.xml", "error_push_token_invalid")
        val arabic = value("values-ar/strings.xml", "error_push_token_invalid")
        assertEquals("The notification setting could not be updated.", english)
        assertEquals("تعذر تحديث إعداد الإشعارات.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("token", ignoreCase = true))
            assertFalse(it.contains("device", ignoreCase = true))
            assertFalse(it.contains("provider", ignoreCase = true))
            assertFalse(it.contains("length", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    @Test public fun importMessagesRevealNoFilePayloadRowOrParserDetails(): Unit {
        val english = value("values/strings.xml", "error_import_invalid")
        val arabic = value("values-ar/strings.xml", "error_import_invalid")
        assertEquals("The import could not be accepted.", english)
        assertEquals("تعذر قبول الاستيراد.", arabic)
        listOf(english, arabic).forEach {
            assertFalse(it.contains("file", ignoreCase = true))
            assertFalse(it.contains("payload", ignoreCase = true))
            assertFalse(it.contains("row", ignoreCase = true))
            assertFalse(it.contains("parser", ignoreCase = true))
            assertFalse(it.contains("threshold", ignoreCase = true))
            assertFalse(it.contains("correlation", ignoreCase = true))
        }
    }

    private fun value(relative: String, name: String): String {
        val root = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        val file = root.resolve("src/main/res").resolve(relative)
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val document = Files.newInputStream(file).use { input ->
            factory.newDocumentBuilder().parse(input)
        }
        val strings = document.getElementsByTagName("string")
        for (index in 0 until strings.length) {
            val element = strings.item(index)
            if (element.attributes.getNamedItem("name").nodeValue == name) return element.textContent
        }
        throw AssertionError("Missing Android string $name")
    }
}
