package com.minduel.feature.auth

import androidx.annotation.StringRes

/** Selects safe, action-specific credential feedback without exposing account existence. */
public object AuthenticationFailureMessage {
    @StringRes
    public fun forMode(mode: AuthenticationMode): Int =
        when (mode) {
            AuthenticationMode.LOGIN -> R.string.auth_login_failed
            AuthenticationMode.STARTER -> R.string.auth_registration_failed
            AuthenticationMode.RECOVERY -> R.string.auth_recovery_failed
        }
}
