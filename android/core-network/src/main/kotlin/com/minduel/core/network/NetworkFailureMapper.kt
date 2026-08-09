package com.minduel.core.network

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

public enum class NetworkFailureKind {
    OFFLINE,
    VALIDATION,
    COOLDOWN,
    AUTHENTICATION,
    MAINTENANCE,
    UNSUPPORTED_VERSION,
    DEPENDENCY_UNAVAILABLE,
    UNKNOWN,
}

/** Maps transport/problem details to stable UI categories without exposing server internals. */
public object NetworkFailureMapper {
    @Suppress("CyclomaticComplexMethod", "ReturnCount") // Ordered mapping is the auditable transport-to-UI policy table.
    public fun classify(error: Throwable): NetworkFailureKind {
        if (error is UnknownHostException || error is ConnectException || error is SocketTimeoutException) {
            return NetworkFailureKind.OFFLINE
        }
        val problem = (error as? MinduelProblemException)?.problem ?: return NetworkFailureKind.UNKNOWN
        val code = problem.code.orEmpty().uppercase()
        return when {
            problem.status == 401 -> NetworkFailureKind.AUTHENTICATION
            problem.status == 426 || code in setOf("CLIENT_VERSION_UNSUPPORTED", "PROTOCOL_VERSION_UNSUPPORTED") ->
                NetworkFailureKind.UNSUPPORTED_VERSION
            problem.status == 429 || code.contains("RATE_LIMIT") || code.contains("COOLDOWN") -> NetworkFailureKind.COOLDOWN
            problem.status in 400..422 -> NetworkFailureKind.VALIDATION
            problem.status == 503 && code.contains("MAINTENANCE") -> NetworkFailureKind.MAINTENANCE
            problem.status in setOf(502, 503, 504) -> NetworkFailureKind.DEPENDENCY_UNAVAILABLE
            else -> NetworkFailureKind.UNKNOWN
        }
    }
}
