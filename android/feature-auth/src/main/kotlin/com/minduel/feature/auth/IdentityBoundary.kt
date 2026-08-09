package com.minduel.feature.auth

data class PublicIdentity(
    val alias: String,
    val curatedAvatarId: String,
) {
    init {
        require(alias.isNotBlank())
        require(curatedAvatarId.isNotBlank())
    }
}

@JvmInline value class PrivateAccountReference(
    val value: String,
) {
    init {
        require(value.isNotBlank())
    }
}
