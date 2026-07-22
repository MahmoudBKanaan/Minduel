package com.minduel.safety.application;

/**
 * Server-side matching / discovery paths that must honour severe pair exclusions (KB BR-005 /
 * matching section).
 */
public enum MatchingPath {
    /** Random affinity queue reservation and pairing. */
    RANDOM_AFFINITY_QUEUE,
    /** Competition-mode queue for a specific catalogue version. */
    COMPETITION_QUEUE,
    /** Profile discovery / recommendation candidates. */
    DISCOVERY_RECOMMENDATION,
    /** Explicit rematch after a completed battle. */
    EXPLICIT_REMATCH,
    /** Direct invite or challenge between two accounts (if enabled). */
    DIRECT_INVITE
}
