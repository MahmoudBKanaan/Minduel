package com.minduel.battle.application.media;

/** Inward-facing LiveKit webhook port. Signature verification stays in infrastructure. */
public interface LiveKitWebhookPort {
    void accept(String body, String authorization);

    class InvalidWebhookException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
