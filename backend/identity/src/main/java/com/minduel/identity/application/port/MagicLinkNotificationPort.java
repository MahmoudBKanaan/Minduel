package com.minduel.identity.application.port;

/** Sends localised magic-link messages without exposing whether an account exists. */
public interface MagicLinkNotificationPort {
    void sendMagicLink(String email, String language, String oneTimeToken, String redirectNonce);
}
