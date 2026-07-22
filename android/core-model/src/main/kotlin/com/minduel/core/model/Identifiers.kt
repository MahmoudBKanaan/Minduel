package com.minduel.core.model
import java.util.UUID
sealed interface EntityId { val value: UUID }
@JvmInline value class AccountId private constructor(override val value: UUID) : EntityId {
    companion object { fun parse(value: String)=AccountId(UUID.fromString(value)); fun new()=AccountId(UUID.randomUUID()) }
    override fun toString()=value.toString()
}
@JvmInline value class BattleId private constructor(override val value: UUID) : EntityId {
    companion object { fun parse(value: String)=BattleId(UUID.fromString(value)); fun new()=BattleId(UUID.randomUUID()) }
    override fun toString()=value.toString()
}
enum class ContentLanguage(val wireName:String) {
    ENGLISH("en"), ARABIC("ar");
    companion object { fun fromWireName(value:String)=entries.singleOrNull { it.wireName==value } ?: throw IllegalArgumentException("Unsupported content language") }
}

