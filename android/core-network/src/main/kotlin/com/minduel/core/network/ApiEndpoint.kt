package com.minduel.core.network
import java.net.URI
@JvmInline value class ApiEndpoint private constructor(val value: URI) {
    companion object { fun parse(raw: String): ApiEndpoint { val uri=URI(raw); require(uri.scheme=="https" && uri.host!=null) { "Production API endpoint must use HTTPS" }; return ApiEndpoint(uri) } }
}
