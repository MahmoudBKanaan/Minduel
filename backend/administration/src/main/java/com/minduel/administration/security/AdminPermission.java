package com.minduel.administration.security;

/** Fine-grained permissions checked inside authoritative admin application services. */
public enum AdminPermission {
    CONTENT_READ,
    CONTENT_AUTHOR,
    CONTENT_APPROVE,
    CONTENT_PUBLISH,
    MODERATION_READ,
    MODERATION_INVESTIGATE,
    MODERATION_SANCTION,
    APPEAL_DECIDE,
    PRIVACY_READ,
    PRIVACY_WRITE,
    SUPPORT_READ,
    SUPPORT_WRITE,
    CONFIGURATION_READ,
    CONFIGURATION_WRITE,
    OPERATIONS_READ,
    OPERATIONS_WRITE,
    AUDIT_READ,
    RELEASE_EVIDENCE_READ,
    ACCESS_REVIEW_WRITE,
    RELEASE_EVIDENCE_WRITE
}
