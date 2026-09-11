package com.minduel.administration.security;

import java.util.Locale;

/** The only administrator roles accepted from authoritative server-side identity records. */
public enum AdminRole {
    CONTENT_EDITOR,
    CONTENT_REVIEWER,
    MODERATOR,
    TRUST_SAFETY_LEAD,
    PRIVACY_OPERATOR,
    SUPPORT_AGENT,
    SYSTEM_ADMINISTRATOR,
    SECURITY_AUDITOR;

    public static AdminRole parse(String value) {
        return valueOf(value.strip().toUpperCase(Locale.ROOT));
    }
}
