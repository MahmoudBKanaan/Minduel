package com.minduel.feature.auth

/** Apply only the response for the email and account flow that requested it. */
public fun AuthenticationUiState.withEmailCodeChallenge(
    requestedEmail: String,
    requestedMode: AuthenticationMode,
    newChallengeId: String,
    cooldownUntil: Long,
    localDevelopmentCode: String?,
    localAutofillEnabled: Boolean,
): AuthenticationUiState {
    if (!email.trim().equals(requestedEmail.trim(), ignoreCase = true) || mode != requestedMode) return this
    val preview = localDevelopmentCode?.takeIf { localAutofillEnabled && it.matches(Regex("[0-9]{6}")) }
    return copy(
        challengeId = newChallengeId,
        codeEmail = requestedEmail.trim(),
        verificationCode = preview ?: if (challengeId == newChallengeId) verificationCode else "",
        cooldownUntilEpochMillis = cooldownUntil,
    )
}
