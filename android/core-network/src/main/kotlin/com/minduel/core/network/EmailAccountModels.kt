package com.minduel.core.network

/** Contract: email-code, register, password/login and password/reset under /v1/auth. */
public data class EmailCodeChallenge(
    val challengeId: String,
    val cooldownSeconds: Int,
    val expiresInSeconds: Int,
    val localDevelopmentCode: String? = null,
) {
    override fun toString(): String = "EmailCodeChallenge[redacted]"
}

public class EmailAccountRequest(
    public val email: String,
    public val password: String,
    public val deviceId: String,
    public val deviceName: String,
    public val challengeId: String? = null,
    public val code: String? = null,
    public val name: String? = null,
    public val sex: String? = null,
    public val ageBand: String? = null,
) {
    internal fun fields(action: String): List<Pair<String, String>> {
        require(action in setOf("register", "password/login", "password/reset"))
        val values = mutableListOf("email" to email, "password" to password, "deviceId" to deviceId, "deviceName" to deviceName)
        if (action != "password/login") {
            challengeId?.let { values.add("challengeId" to it) }
            code?.let { values.add("code" to it) }
        }
        if (action == "register") {
            name?.let { values.add("name" to it) }
            sex?.let { values.add("sex" to it) }
            ageBand?.let { values.add("ageBand" to it) }
        }
        return values
    }

    override fun toString(): String = "EmailAccountRequest[redacted]"
}
