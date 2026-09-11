package com.minduel.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.encoder.EncoderBase;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.common.logging.LogRedaction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Emits one redacted JSON object per line. Arbitrary MDC values are deliberately excluded. */
public final class StructuredJsonEncoder extends EncoderBase<ILoggingEvent> {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String[] SAFE_MDC_KEYS = {
        "correlationId", "apiBoundary", "trace_id", "span_id", "traceId", "spanId"
    };

    @Override
    public byte[] encode(ILoggingEvent event) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("timestamp", Instant.ofEpochMilli(event.getTimeStamp()).toString());
        record.put("severity", event.getLevel().toString());
        record.put("service", "minduel-backend");
        record.put("logger", LogRedaction.requireNonSensitive(event.getLoggerName()));
        record.put("thread", LogRedaction.requireNonSensitive(event.getThreadName()));
        record.put("message", LogRedaction.requireNonSensitive(event.getFormattedMessage()));

        Map<String, String> mdc = event.getMDCPropertyMap();
        for (String key : SAFE_MDC_KEYS) {
            String value = mdc.get(key);
            if (value != null && !value.isBlank()) {
                record.put(key, LogRedaction.requireNonSensitive(value));
            }
        }
        if (event.getThrowableProxy() != null) {
            record.put(
                    "exception",
                    LogRedaction.requireNonSensitive(ThrowableProxyUtil.asString(event.getThrowableProxy())));
        }
        try {
            return (JSON.writeValueAsString(record) + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException failure) {
            return ("{\"severity\":\"ERROR\",\"service\":\"minduel-backend\","
                            + "\"message\":\"structured-log-encoding-failed\"}"
                            + System.lineSeparator())
                    .getBytes(StandardCharsets.UTF_8);
        }
    }

    @Override
    public byte[] headerBytes() {
        return null;
    }

    @Override
    public byte[] footerBytes() {
        return null;
    }
}
