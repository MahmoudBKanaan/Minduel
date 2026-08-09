package com.minduel.app

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

internal object MagicLinkDeepLinkParser {
    private const val EXPECTED_SCHEME = "https"
    private const val EXPECTED_HOST = "app.minduel.local"
    private const val EXPECTED_PATH = "/auth/magic-link"

    fun token(rawUri: String?): String? {
        val uri = rawUri?.let { runCatching { URI.create(it) }.getOrNull() }
        if (uri == null || !hasExpectedEndpoint(uri) || hasForbiddenAuthorityParts(uri)) return null
        val values =
            uri.rawQuery?.split('&').orEmpty().mapNotNull { pair ->
                val parts = pair.split('=', limit = 2)
                if (parts.size != 2) null else decode(parts[0]) to decode(parts[1])
            }
        return values
            .takeIf { pairs -> pairs.size == 1 && pairs.single().first == "token" }
            ?.single()
            ?.second
            ?.takeIf { it.isNotBlank() && it.length <= 4096 }
    }

    private fun hasExpectedEndpoint(uri: URI): Boolean =
        uri.scheme == EXPECTED_SCHEME && uri.host == EXPECTED_HOST && uri.path == EXPECTED_PATH

    private fun hasForbiddenAuthorityParts(uri: URI): Boolean =
        uri.userInfo != null || uri.port != -1 || uri.fragment != null

    private fun decode(value: String): String = URLDecoder.decode(value, StandardCharsets.UTF_8.name())
}
