package com.minduel.safety.application;

/** Capability bits for moderation / privacy portal RBAC (KB §25 / FR-046). */
public enum ModerationPermission {
    /** Open report queue and case evidence (minimised). */
    REVIEW_REPORTS,
    /** Issue moderation actions (warning through ban). */
    APPLY_ACTIONS,
    /** Decide appeals (with independent-review constraints). */
    DECIDE_APPEALS,
    /** Configure reason codes, escalation and appeal policy. */
    CONFIGURE_POLICY,
    /** Process verified export/deletion and retention exceptions. */
    PROCESS_PRIVACY_RIGHTS,
    /** Read security / privileged audit evidence (read-only). */
    READ_AUDIT_EVIDENCE,
    /** Access affinity vectors (forbidden for support / ordinary roles). */
    ACCESS_VECTORS,
    /** Access restricted safety report notes and full case packs. */
    RESTRICTED_SAFETY_DATA
}
