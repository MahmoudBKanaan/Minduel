package com.minduel.core.model

import java.util.UUID

public sealed interface EntityId {
    public val value: UUID
}

@JvmInline
public value class AccountId private constructor(override public val value: UUID) : EntityId {
    public companion object {
        public fun parse(value: String): AccountId = AccountId(UUID.fromString(value))

        public fun new(): AccountId = AccountId(UUID.randomUUID())
    }

    override public fun toString(): String = value.toString()
}

@JvmInline
public value class BattleId private constructor(override public val value: UUID) : EntityId {
    public companion object {
        public fun parse(value: String): BattleId = BattleId(UUID.fromString(value))

        public fun new(): BattleId = BattleId(UUID.randomUUID())
    }

    override public fun toString(): String = value.toString()
}

public enum class ContentLanguage(public val wireName: String) {
    ENGLISH("en"),
    ARABIC("ar"),
    ;

    public companion object {
        public fun fromWireName(value: String): ContentLanguage =
            entries.singleOrNull { it.wireName == value }
                ?: throw IllegalArgumentException("Unsupported content language")
    }
}
