package com.minduel.core.model

import java.util.UUID

public sealed interface EntityId {
    public val value: UUID
}

@JvmInline
public value class AccountId private constructor(public override val value: UUID) : EntityId {
    public companion object {
        public fun parse(value: String): AccountId = AccountId(UUID.fromString(value))

        public fun new(): AccountId = AccountId(UUID.randomUUID())
    }

    public override fun toString(): String = value.toString()
}

@JvmInline
public value class BattleId private constructor(public override val value: UUID) : EntityId {
    public companion object {
        public fun parse(value: String): BattleId = BattleId(UUID.fromString(value))

        public fun new(): BattleId = BattleId(UUID.randomUUID())
    }

    public override fun toString(): String = value.toString()
}

/**
 * Explicit content / battle language (KB D-004). Only [ENGLISH] and [ARABIC].
 * Never constructed from free-form device locales such as `en-US` (ticket 2325).
 */
public enum class ContentLanguage(public val wireName: String) {
    ENGLISH("en"),
    ARABIC("ar"),
    ;

    public companion object {
        /**
         * @param value must be exactly `en` or `ar` (case-insensitive). Regional tags are rejected.
         */
        public fun fromWireName(value: String): ContentLanguage {
            val trimmed = value.trim()
            require('-' !in trimmed && '_' !in trimmed) {
                "Unsupported content language: regional tags are not allowed"
            }
            val normalized = trimmed.lowercase()
            return entries.singleOrNull { it.wireName == normalized }
                ?: throw IllegalArgumentException("Unsupported content language")
        }

        /** Device locale must never choose battle language. */
        @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
        public fun fromDeviceLocaleTag(tag: String?): ContentLanguage? = null
    }
}
