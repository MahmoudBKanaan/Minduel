package com.minduel.matchmaking.application.port;

/**
 * Emergency matchmaking kill switches (KB §18.4). When active, only <em>new</em> queue joins are
 * blocked — active battles, profile, blocking/reporting and safety operations remain available.
 */
public interface MatchmakingKillSwitchPort {
    /** KS-RANDOM-MATCH: when true, new random queue joins are denied. */
    boolean isRandomMatchDisabled();

    /** KS-COMPETITION-QUEUE: when true, new competition queue joins are denied. */
    boolean isCompetitionQueueDisabled();
}
