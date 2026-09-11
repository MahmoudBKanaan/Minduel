package com.minduel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.logging.LogRedaction;
import org.junit.jupiter.api.Test;

class LogRedactionTest {

    @Test
    void redactsAllProhibitedValueClasses() {
        String input = String.join(
                " | ",
                "Bearer eyJhbGciOiJIUzI1NiJ9.aaa.bbb",
                "authorization=secret-header",
                "refresh_token=rt-secret",
                "access_token=at-secret",
                "password=p@ss",
                "user@example.com",
                "affinity_vector=[0.1,-0.2,0.3]",
                "raw_vector={1,2,3}",
                "assessment_answer=YES",
                "answer_value=NO",
                "report_note=\"private harassment narrative\"",
                "push_token=fcm-xyz",
                "fcm_token=fcm-abc",
                "e2ee_key=material-1",
                "private_key=pk-material",
                "session_key=sk-material",
                "id_token=jwt-assertion",
                "provider_assertion=saml-blob",
                "jwt=compact.jwt.value",
                "alias=PrivateName",
                "bio=private-biography",
                "{\"assessment_answer\":\"sensitive-json-answer\",\"private_profile\":{\"city\":\"Riyadh\"}}");

        String redacted = LogRedaction.redact(input);

        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"));
        assertFalse(redacted.contains("secret-header"));
        assertFalse(redacted.contains("rt-secret"));
        assertFalse(redacted.contains("at-secret"));
        assertFalse(redacted.contains("p@ss"));
        assertFalse(redacted.contains("user@example.com"));
        assertFalse(redacted.contains("0.1,-0.2"));
        assertFalse(redacted.contains("{1,2,3}"));
        assertFalse(redacted.contains("YES"));
        assertFalse(redacted.contains("NO"));
        assertFalse(redacted.contains("harassment narrative"));
        assertFalse(redacted.contains("fcm-xyz"));
        assertFalse(redacted.contains("fcm-abc"));
        assertFalse(redacted.contains("material-1"));
        assertFalse(redacted.contains("pk-material"));
        assertFalse(redacted.contains("sk-material"));
        assertFalse(redacted.contains("jwt-assertion"));
        assertFalse(redacted.contains("saml-blob"));
        assertFalse(redacted.contains("compact.jwt.value"));
        assertFalse(redacted.contains("PrivateName"));
        assertFalse(redacted.contains("private-biography"));
        assertFalse(redacted.contains("sensitive-json-answer"));
        assertFalse(redacted.contains("Riyadh"));
        assertTrue(redacted.contains(LogRedaction.REDACTED));
    }

    @Test
    void escapesControlCharactersBeforeAndWithinRedaction() {
        String injected = "ok\r\nINFO fake-line\u0007\u001b[31mpassword=secret\u0000";
        String escapedOnly = LogRedaction.escapeControlCharacters(injected);
        assertFalse(escapedOnly.contains("\r"));
        assertFalse(escapedOnly.contains("\n"));
        assertFalse(escapedOnly.contains("\u0007"));
        assertFalse(escapedOnly.contains("\u001b"));
        assertFalse(escapedOnly.contains("\u0000"));
        assertTrue(escapedOnly.contains("\\u000d"));
        assertTrue(escapedOnly.contains("\\u000a"));
        assertTrue(escapedOnly.contains("\\u0007"));
        assertTrue(escapedOnly.contains("\\u001b"));
        assertTrue(escapedOnly.contains("\\u0000"));
        // Tab is preserved.
        assertEquals("a\\u000ab", LogRedaction.escapeControlCharacters("a\nb"));
        assertEquals("a\tb", LogRedaction.escapeControlCharacters("a\tb"));

        String redacted = LogRedaction.redact(injected);
        assertFalse(redacted.contains("secret"));
        assertFalse(redacted.contains("\n"));
        assertTrue(redacted.contains(LogRedaction.REDACTED) || redacted.contains("password="));
        assertTrue(redacted.contains("\\u000a") || redacted.contains("\\u000d"));
    }

    @Test
    void redactsBearerAndRefreshTokens() {
        String input = "Authorization: Bearer abc.def.ghi refresh_token=rt-secret access_token=at-secret";
        String redacted = LogRedaction.redact(input);
        assertTrue(redacted.contains(LogRedaction.REDACTED));
        assertFalse(redacted.contains("abc.def.ghi"));
        assertFalse(redacted.contains("rt-secret"));
        assertFalse(redacted.contains("at-secret"));
    }

    @Test
    void nullSafeAndArgsHelper() {
        assertNull(LogRedaction.redact(null));
        assertEquals("", LogRedaction.redact(""));
        Object[] redacted = LogRedaction.redactArgs("Bearer secret-token", "ok");
        assertTrue(String.valueOf(redacted[0]).contains(LogRedaction.REDACTED));
        assertFalse(String.valueOf(redacted[0]).contains("secret-token"));
        assertEquals("ok", redacted[1]);
    }
}
