package com.minduel.app.architecture

/**
 * Keeps process-restored screens usable without persisting short-lived access tokens.
 *
 * A protected request carrying the placeholder receives a 401, which activates the HTTP client's
 * serialized refresh authenticator. The placeholder is process-only and never persisted.
 */
internal object SessionRecoveryPolicy {
    private const val REFRESH_REQUIRED_TOKEN = "refresh-required"

    fun canRecover(
        accessToken: String?,
        hasRefreshCredential: Boolean,
    ): Boolean = !accessToken.isNullOrBlank() || hasRefreshCredential

    fun tokenForRequest(
        accessToken: String?,
        hasRefreshCredential: Boolean,
    ): String? = accessToken?.takeIf(String::isNotBlank) ?: REFRESH_REQUIRED_TOKEN.takeIf { hasRefreshCredential }
}
