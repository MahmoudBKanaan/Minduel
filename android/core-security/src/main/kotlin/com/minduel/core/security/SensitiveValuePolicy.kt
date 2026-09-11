package com.minduel.core.security

public object SensitiveValuePolicy {
    public const val ANDROID_KEYSTORE_PROVIDER: String = "AndroidKeyStore"

    public fun redact(value: String?): String = if (value.isNullOrEmpty()) "<empty>" else "<redacted>"
}
