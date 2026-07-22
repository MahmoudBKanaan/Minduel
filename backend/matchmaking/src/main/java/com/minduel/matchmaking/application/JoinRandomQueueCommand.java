package com.minduel.matchmaking.application;

import java.util.HashSet;
import java.util.List;

public record JoinRandomQueueCommand(
        Language language,
        String protocolVersion,
        List<String> contentBoundaries,
        boolean microphoneReady,
        NetworkClass networkClass,
        String idempotencyKey) {
    public JoinRandomQueueCommand {
        contentBoundaries = List.copyOf(contentBoundaries);
        if (language == null
                || protocolVersion == null
                || protocolVersion.isBlank()
                || protocolVersion.length() > 64
                || !microphoneReady
                || networkClass == null
                || contentBoundaries.size() > 16
                || new HashSet<>(contentBoundaries).size() != contentBoundaries.size()
                || idempotencyKey == null
                || idempotencyKey.length() < 16
                || idempotencyKey.length() > 128) throw new IllegalArgumentException("Queue request invalid");
    }

    public enum Language {
        en,
        ar
    }

    public enum NetworkClass {
        LOW,
        MEDIUM,
        HIGH
    }
}
