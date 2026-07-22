package com.minduel.safety.application;

import java.util.Optional;
import java.util.UUID;

/**
 * Resolves report targets and authorises battle/history/profile report context (KB §15).
 */
public interface ReportContextPort {
    /** Maps a public participant / profile handle id to an account id when visible to the reporter. */
    Optional<UUID> resolveTargetAccountId(UUID targetParticipantId);

    boolean canReportInBattle(UUID reporterAccountId, UUID battleId, UUID targetAccountId);

    boolean canReportInHistory(UUID reporterAccountId, UUID battleId, UUID targetAccountId);

    boolean canReportProfile(UUID reporterAccountId, UUID targetAccountId);
}
