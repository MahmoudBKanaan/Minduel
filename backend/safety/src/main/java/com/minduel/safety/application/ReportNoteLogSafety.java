package com.minduel.safety.application;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Ensures ordinary application logs never include report note plaintext (KB NFR-012 / PRIV log
 * rules).
 */
public final class ReportNoteLogSafety {
    private ReportNoteLogSafety() {}

    /**
     * Safe log line for a submitted report — reason code and identifiers only; never the free-text
     * note.
     */
    public static String submittedEvent(UUID reportId, UUID reporterAccountId, String reasonCode) {
        Objects.requireNonNull(reportId, "reportId");
        Objects.requireNonNull(reporterAccountId, "reporterAccountId");
        Objects.requireNonNull(reasonCode, "reasonCode");
        return "event=report_submitted reportId="
                + reportId
                + " reporterAccountId="
                + reporterAccountId
                + " reasonCode="
                + reasonCode.strip().toUpperCase(Locale.ROOT);
    }

    /** Returns true when a log message appears to contain free-text note material. */
    public static boolean appearsToContainNotePlaintext(String logLine, String notePlaintext) {
        if (logLine == null || notePlaintext == null || notePlaintext.isBlank()) {
            return false;
        }
        return logLine.contains(notePlaintext);
    }
}
