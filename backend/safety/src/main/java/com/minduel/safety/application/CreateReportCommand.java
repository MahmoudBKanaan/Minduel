package com.minduel.safety.application;

import java.text.BreakIterator;
import java.util.Locale;
import java.util.UUID;

public record CreateReportCommand(
        String reasonCode,
        ContextType contextType,
        UUID battleId,
        UUID targetParticipantId,
        String note,
        boolean blockAlso,
        String idempotencyKey) {
    public CreateReportCommand {
        if (reasonCode == null
                || !reasonCode.matches("^[A-Z][A-Z0-9_]{1,63}$")
                || contextType == null
                || targetParticipantId == null
                || note == null
                || graphemeCount(note) > 1000) {
            throw new IllegalArgumentException("Valid report fields required");
        }
        // Approved catalogue is enforced at use-case boundary via ReportReason.fromCode.
        boolean requiresBattleId = contextType == ContextType.BATTLE || contextType == ContextType.HISTORY;
        if (requiresBattleId != (battleId != null)) {
            throw new IllegalArgumentException("Battle context must contain exactly one battle identifier");
        }
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9._:-]{16,128}$")) {
            throw new IllegalArgumentException("Valid idempotency key required");
        }
    }

    public enum ContextType {
        BATTLE,
        PROFILE,
        HISTORY
    }

    private static int graphemeCount(String value) {
        BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(value);
        int count = 0;
        for (int end = iterator.first(); (end = iterator.next()) != BreakIterator.DONE; count++) {}
        return count;
    }
}
