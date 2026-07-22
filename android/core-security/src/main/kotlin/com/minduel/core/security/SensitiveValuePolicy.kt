package com.minduel.core.security

public object SensitiveValuePolicy {
    public const val AndroidKeystoreProvider: String = "AndroidKeyStore"

    public fun redact(value: String?): String = if (value.isNullOrEmpty()) "<empty>" else "<redacted>"
}
