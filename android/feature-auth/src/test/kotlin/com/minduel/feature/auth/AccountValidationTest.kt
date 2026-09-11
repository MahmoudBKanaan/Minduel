package com.minduel.feature.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountValidationTest {
    private val valid =
        AuthenticationUiState(
            alias = "Test Person",
            email = "person@example.com",
            password = "Correct horse battery",
            challengeId = "challenge",
            codeEmail = "person@example.com",
            verificationCode = "012345",
            sex = AccountSex.OTHER,
            ageBand = AccountAgeBand.AGE_18_29,
        )

    @Test fun acceptsCompleteRegistrationAndLeadingZeroCode() {
        assertNull(AccountValidation.validate(valid))
    }

    @Test fun changingEmailInvalidatesPreviouslySentCode() {
        assertEquals(AccountValidationError.CODE, AccountValidation.validate(valid.copy(email = "different@example.com")))
    }

    @Test fun requiresBothDemographicChoices() {
        assertEquals(AccountValidationError.SEX, AccountValidation.validate(valid.copy(sex = null)))
        assertEquals(AccountValidationError.AGE, AccountValidation.validate(valid.copy(ageBand = null)))
    }

    @Test fun rejectsPasswordsThatBcryptWouldTruncateIncludingUnicode() {
        assertEquals(AccountValidationError.PASSWORD, AccountValidation.validate(valid.copy(password = "a".repeat(73))))
        assertEquals(AccountValidationError.PASSWORD, AccountValidation.validate(valid.copy(password = "Aa" + "س".repeat(36))))
    }

    @Test fun newPasswordsRequireEightCharactersUppercaseAndLowercase() {
        assertNull(AccountValidation.validate(valid.copy(password = "Abcdefgh")))
        assertEquals(AccountValidationError.PASSWORD, AccountValidation.validate(valid.copy(password = "Abcdefg")))
        assertEquals(AccountValidationError.PASSWORD, AccountValidation.validate(valid.copy(password = "abcdefgh")))
        assertEquals(AccountValidationError.PASSWORD, AccountValidation.validate(valid.copy(password = "ABCDEFGH")))
    }

    @Test fun loginDoesNotRequireRegistrationFields() {
        assertNull(
            AccountValidation.validate(
                AuthenticationUiState(
                    mode = AuthenticationMode.LOGIN,
                    email = "person@example.com",
                    password = "correct horse battery",
                ),
            ),
        )
    }

    @Test fun loginDistinguishesAMissingPasswordFromPasswordPolicyFailures() {
        val login = valid.copy(mode = AuthenticationMode.LOGIN, alias = "", sex = null, ageBand = null)
        assertEquals(AccountValidationError.PASSWORD_REQUIRED, AccountValidation.validate(login.copy(password = "")))
        assertEquals(AccountValidationError.PASSWORD, AccountValidation.validate(login.copy(password = "a".repeat(73))))
    }

    @Test fun recoveryRequiresEmailOwnershipButNotDemographics() {
        assertNull(AccountValidation.validate(valid.copy(mode = AuthenticationMode.RECOVERY, alias = "", sex = null, ageBand = null)))
        assertNull(
            AccountValidation.validate(
                valid.copy(mode = AuthenticationMode.RECOVERY, alias = "", password = "Abcdefgh", sex = null, ageBand = null),
            ),
        )
        assertEquals(
            AccountValidationError.CODE,
            AccountValidation.validate(valid.copy(mode = AuthenticationMode.RECOVERY, challengeId = null)),
        )
    }
}
