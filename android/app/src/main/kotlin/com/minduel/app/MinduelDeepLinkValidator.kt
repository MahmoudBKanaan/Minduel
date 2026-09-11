package com.minduel.app

import java.net.URI

/** Strict allow-list for externally supplied navigation. Authorization is rechecked by the ViewModel. */
internal object MinduelDeepLinkValidator {
    private const val SCHEME = "https"
    private const val HOST = "app.minduel.local"

    private val destinations =
        mapOf(
            "/app/discovery" to MinduelStage.DISCOVERY,
            "/app/profile" to MinduelStage.PROFILE,
            "/app/settings" to MinduelStage.SETTINGS,
            "/app/privacy" to MinduelStage.PRIVACY,
            "/app/history" to MinduelStage.HISTORY,
        )

    fun destination(rawUri: String?): MinduelStage? {
        val uri = rawUri?.let { runCatching { URI.create(it) }.getOrNull() }
        return uri?.takeIf(::isAllowed)?.let { destinations[it.path] }
    }

    private fun isAllowed(uri: URI): Boolean =
        uri.scheme == SCHEME && uri.host == HOST && !hasForbiddenParts(uri)

    private fun hasForbiddenParts(uri: URI): Boolean =
        uri.userInfo != null || uri.port != -1 || uri.fragment != null || uri.query != null
}
