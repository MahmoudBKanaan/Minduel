package com.minduel.feature.auth

public enum class AccountValidationError { NAME, EMAIL, PASSWORD_REQUIRED, PASSWORD, CODE, SEX, AGE }

/** Shared validation keeps button, IME and repeated submissions on the same rules. */
public object AccountValidation {
    public fun emailValid(email: String): Boolean =
        email.trim().length <= 254 && Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(email.trim())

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
                (state.mode != AuthenticationMode.LOGIN && state.password.length < 12) -> AccountValidationError.PASSWORD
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
