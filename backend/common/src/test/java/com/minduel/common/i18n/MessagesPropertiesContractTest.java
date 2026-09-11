package com.minduel.common.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.common.error.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Contract tests for backend i18n message bundles (ticket 2320).
 * Ensures every ErrorCode has EN/AR safe user messages without internal leakage.
 */
class MessagesPropertiesContractTest {

    @Test
    void englishAndArabicBundlesExistAndCoverErrorCodes() throws IOException {
        Properties en = load("i18n/messages_en.properties");
        Properties ar = load("i18n/messages_ar.properties");

        assertFalse(en.isEmpty());
        assertFalse(ar.isEmpty());
        assertEquals(en.stringPropertyNames(), ar.stringPropertyNames());

        Set<String> required = new HashSet<>();
        for (ErrorCode code : EnumSet.allOf(ErrorCode.class)) {
            required.add(code.localisationKey());
        }
        for (String key : required) {
            assertTrue(en.containsKey(key), "missing EN " + key);
            assertTrue(ar.containsKey(key), "missing AR " + key);
            assertFalse(en.getProperty(key).isBlank());
            assertFalse(ar.getProperty(key).isBlank());
            assertSafe(en.getProperty(key));
            assertSafe(ar.getProperty(key));
        }
    }

    private static void assertSafe(String message) {
        String lower = message.toLowerCase();
        assertFalse(lower.contains("exception"));
        assertFalse(lower.contains("stack"));
        assertFalse(lower.contains("sql"));
        assertFalse(lower.contains("nullpointer"));
        assertFalse(lower.contains("jdbc"));
        assertFalse(message.contains("\n"));
    }

    private static Properties load(String path) throws IOException {
        try (InputStream in =
                MessagesPropertiesContractTest.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("missing classpath resource " + path);
            }
            Properties props = new Properties();
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return props;
        }
    }
}
