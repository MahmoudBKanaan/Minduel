package com.minduel.privacy.application;

import java.text.BreakIterator;
import java.util.Locale;

public record RequestDeletionCommand(
        String reason, String recentAuthenticationToken, String confirmationText, String idempotencyKey) {
    public RequestDeletionCommand {
        if (reason != null && graphemeCount(reason) > 1000) {
            throw new IllegalArgumentException("Deletion reason exceeds 1000 graphemes");
        }
        if (recentAuthenticationToken == null
                || recentAuthenticationToken.isBlank()
                || recentAuthenticationToken.length() > 4096) {
            throw new IllegalArgumentException("Recent authentication proof required");
        }
        if (!"DELETE MY ACCOUNT".equals(confirmationText)) {
            throw new IllegalArgumentException("Exact deletion confirmation required");
        }
        if (idempotencyKey == null || !idempotencyKey.matches("^[A-Za-z0-9._:-]{16,128}$")) {
            throw new IllegalArgumentException("Valid idempotency key required");
        }
    }

    private static int graphemeCount(String value) {
        BreakIterator iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(value);
        int count = 0;
        for (int end = iterator.first(); (end = iterator.next()) != BreakIterator.DONE; count++) {}
        return count;
    }
}
