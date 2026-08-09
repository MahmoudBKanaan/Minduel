package com.minduel.logging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StructuredJsonEncoderTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void emitsOneRedactedJsonRecordWithOnlyApprovedMdc() throws Exception {
        ILoggingEvent event = mock(ILoggingEvent.class);
        when(event.getTimeStamp()).thenReturn(1_700_000_000_000L);
        when(event.getLevel()).thenReturn(Level.INFO);
        when(event.getLoggerName()).thenReturn("com.minduel.Example");
        when(event.getThreadName()).thenReturn("test-thread");
        when(event.getFormattedMessage()).thenReturn("assessment_answer=private alias=PrivateName Bearer abc.def.ghi");
        when(event.getMDCPropertyMap())
                .thenReturn(Map.of(
                        "correlationId", "0e03487a-b78f-4b88-8f54-9d83dfb583f6",
                        "access_token", "must-not-be-exported"));

        String line = new String(new StructuredJsonEncoder().encode(event), StandardCharsets.UTF_8);
        JsonNode record = JSON.readTree(line);

        assertEquals("minduel-backend", record.path("service").asText());
        assertEquals(
                "0e03487a-b78f-4b88-8f54-9d83dfb583f6",
                record.path("correlationId").asText());
        assertTrue(record.path("message").asText().contains("[REDACTED]"));
        assertFalse(line.contains("PrivateName"));
        assertFalse(line.contains("abc.def.ghi"));
        assertFalse(line.contains("must-not-be-exported"));
        assertFalse(record.has("access_token"));
        assertTrue(line.endsWith(System.lineSeparator()));
    }
}
