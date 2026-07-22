package com.minduel.safety.application;

import java.text.BreakIterator;
import java.util.Locale;
import java.util.UUID;

public record CreateAppealCommand(UUID moderationActionId, String statement, String idempotencyKey) {
    public CreateAppealCommand {
        if (moderationActionId == null || statement == null || statement.isBlank()
                || graphemeCount(statement) > 2000) {
            throw new IllegalArgumentException("Valid moderation action and statement required");
        }
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9._:-]{16,128}$")) {
            throw new IllegalArgumentException("Valid idempotency key required");
        }
    }

    private static int graphemeCount(String value) {
        BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(value);
        int count = 0;
        for (int end = iterator.first(); (end = iterator.next()) != BreakIterator.DONE; count++) { }
        return count;
    }
}
