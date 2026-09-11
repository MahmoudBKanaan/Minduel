package com.minduel.core.network

import java.net.URI

@JvmInline
public value class ApiEndpoint private constructor(
    public val value: URI,
) {
    public companion object {
        public fun parse(raw: String): ApiEndpoint {
            val uri = URI(raw)
            require(uri.scheme == "https" && uri.host != null) { "Production API endpoint must use HTTPS" }
            return ApiEndpoint(uri)
        }
    }
}
