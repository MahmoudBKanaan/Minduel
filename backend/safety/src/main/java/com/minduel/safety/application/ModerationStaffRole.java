package com.minduel.safety.application;

/**
 * Privileged portal / safety roles (KB §25.1) plus ordinary participant for matrix tests.
 *
 * <p>Ordinary participants never receive admin safety permissions.
 */
public enum ModerationStaffRole {
    /** Review reports and apply permitted actions. */
    MODERATOR,
    /** Configure policy reason codes, severe escalation and appeal rules. */
    TRUST_AND_SAFETY_LEAD,
    /** Account/technical issues only; no vector or restricted safety access. */
    SUPPORT_AGENT,
    /** Verified privacy rights and retention exceptions. */
    PRIVACY_OPERATOR,
    /** Read security and privileged audit evidence without editing product data. */
    SECURITY_AUDITOR,
    /** Live-game participant principal — not staff. */
    ORDINARY_PARTICIPANT
}
