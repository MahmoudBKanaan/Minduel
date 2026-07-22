package com.minduel.core.common

private val stableCode = Regex("[A-Z][A-Z0-9_]{2,63}")

@JvmInline
value class ErrorCode(val value: String) {
    init {
        require(stableCode.matches(value)) { "ErrorCode must be a stable UPPER_SNAKE_CASE identifier" }
    }
}

sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>
    data class Failure(val code: ErrorCode, val cause: Throwable? = null) : Outcome<Nothing>
}

