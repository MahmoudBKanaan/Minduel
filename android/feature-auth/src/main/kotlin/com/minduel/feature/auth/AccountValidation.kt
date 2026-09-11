package com.minduel.feature.auth

public enum class AccountValidationError { NAME, EMAIL, PASSWORD_REQUIRED, PASSWORD, CODE, SEX, AGE }

/** Shared validation keeps button, IME and repeated submissions on the same rules. */
public object AccountValidation {
    private const val MIN_PASSWORD_LENGTH: Int = 8

    public fun emailValid(email: String): Boolean =
        email.trim().length <= 254 && Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(email.trim())

    public fun newPasswordValid(password: String): Boolean =
        password.length >= MIN_PASSWORD_LENGTH &&
            password.any { it in 'A'..'Z' } &&
            password.any { it in 'a'..'z' } &&
            password.toByteArray(Charsets.UTF_8).size <= 72

    public fun validate(state: AuthenticationUiState): AccountValidationError? =
        when {
            state.mode == AuthenticationMode.STARTER &&
                (
                    state.alias.trim().length !in 2..60 ||
                        state.alias.any {
                            it.isISOControl()
                        }
                ) -> AccountValidationError.NAME
            !emailValid(state.email) -> AccountValidationError.EMAIL
            state.mode == AuthenticationMode.LOGIN && state.password.isEmpty() -> AccountValidationError.PASSWORD_REQUIRED
            state.password.toByteArray(Charsets.UTF_8).size > 72 ||
                (state.mode != AuthenticationMode.LOGIN && !newPasswordValid(state.password)) -> AccountValidationError.PASSWORD
            state.mode != AuthenticationMode.LOGIN &&
                (
                    state.challengeId == null ||
                        !state.verificationCode.matches(Regex("[0-9]{6}")) ||
                        !state.email.trim().equals(state.codeEmail, ignoreCase = true)
                ) -> AccountValidationError.CODE
            state.mode == AuthenticationMode.STARTER && state.sex == null -> AccountValidationError.SEX
            state.mode == AuthenticationMode.STARTER && state.ageBand == null -> AccountValidationError.AGE
            else -> null
        }
}
