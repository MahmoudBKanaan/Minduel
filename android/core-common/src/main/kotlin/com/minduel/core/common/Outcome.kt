package com.minduel.core.common

private val stableCode = Regex("[A-Z][A-Z0-9_]{2,63}")

@JvmInline
public value class ErrorCode(public val value: String) {
    init {
        require(stableCode.matches(value)) { "ErrorCode must be a stable UPPER_SNAKE_CASE identifier" }
    }
}

public sealed interface Outcome<out T> {
    public data class Success<T>(public val value: T) : Outcome<T>
    public data class Failure(public val code: ErrorCode, public val cause: Throwable? = null) : Outcome<Nothing>
}
