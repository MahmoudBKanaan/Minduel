package com.minduel.safety.domain;

import java.util.Locale;
import java.util.Objects;

/**
 * Approved stable report reason codes (KB §15 / VAL report reason).
 *
 * <p>Codes are machine-stable English identifiers. Display copy is localised separately (EN/AR
 * product strings) and must not be stored on the report row.
 *
 * <p>Production activation of each reason requires Trust and Safety sign-off ({@link
 * #productionActivationStatus()}).
 */
public enum ReportReason {
    /** Ticket 1384 — pending Trust and Safety production activation. */
    HARASSMENT,
    /** Ticket 1385 — pending Trust and Safety production activation. */
    HATE,
    /** Ticket 1386 — pending Trust and Safety production activation. */
    THREAT,
    /** Ticket 1387 — pending Trust and Safety production activation. */
    SEXUAL_CONTENT,
    /** Ticket 1388 — pending Trust and Safety production activation. */
    PERSONAL_DATA,
    /** Ticket 1389 — pending Trust and Safety production activation. */
    SPAM,
    /** Ticket 1390 — pending Trust and Safety production activation. */
    IMPERSONATION,
    /** Ticket 1391 — pending Trust and Safety production activation. */
    SELF_HARM_RISK,
    /** Ticket 1392 — pending Trust and Safety production activation. */
    ILLEGAL_ACTIVITY,
    /** Ticket 1393 — pending Trust and Safety production activation. */
    OTHER;

    public static final int MAX_CODE_LENGTH = 60;

    public enum ProductionActivationStatus {
        /** Catalogue defined; not yet T&amp;S-approved for live client menus. */
        PENDING_TRUST_AND_SAFETY_APPROVAL,
        /** Approved for production product surfaces. */
        APPROVED_FOR_PRODUCTION
    }

    /**
     * Batch 1384–1388 reasons ship as catalogue content but remain pending T&amp;S activation
     * until explicitly approved.
     */
    public ProductionActivationStatus productionActivationStatus() {
        return switch (this) {
            case HARASSMENT, HATE, THREAT, SEXUAL_CONTENT, PERSONAL_DATA ->
                    ProductionActivationStatus.PENDING_TRUST_AND_SAFETY_APPROVAL;
            case SPAM, IMPERSONATION, SELF_HARM_RISK, ILLEGAL_ACTIVITY, OTHER ->
                    ProductionActivationStatus.PENDING_TRUST_AND_SAFETY_APPROVAL;
        };
    }

    /** Reasons introduced/activated in content tickets 1384–1388. */
    public static java.util.List<ReportReason> contentBatch1384To1388() {
        return java.util.List.of(HARASSMENT, HATE, THREAT, SEXUAL_CONTENT, PERSONAL_DATA);
    }

    /** Reasons introduced/activated in content tickets 1389–1393. */
    public static java.util.List<ReportReason> contentBatch1389To1393() {
        return java.util.List.of(SPAM, IMPERSONATION, SELF_HARM_RISK, ILLEGAL_ACTIVITY, OTHER);
    }

    /** Full catalogue requiring T&amp;S production activation. */
    public static java.util.List<ReportReason> fullCatalogue() {
        return java.util.List.of(values());
    }

    /** Stable wire / persistence code (enum name). */
    public String code() {
        return name();
    }

    /**
     * Localisation key for English product copy, e.g. {@code safety.report.reason.en.harassment}.
     */
    public String englishLocalisationKey() {
        return "safety.report.reason.en." + localisationSlug();
    }

    /**
     * Localisation key for Arabic product copy, e.g. {@code safety.report.reason.ar.harassment}.
     */
    public String arabicLocalisationKey() {
        return "safety.report.reason.ar." + localisationSlug();
    }

    public String localisationSlug() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ReportReason fromCode(String raw) {
        Objects.requireNonNull(raw, "reasonCode");
        String code = raw.strip().toUpperCase(Locale.ROOT);
        if (code.isEmpty() || code.length() > MAX_CODE_LENGTH) {
            throw new IllegalArgumentException("reasonCode must contain 1..60 characters");
        }
        try {
            return ReportReason.valueOf(code);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("unsupported report reason: " + raw, ex);
        }
    }

    public static boolean isApproved(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        try {
            fromCode(raw);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
