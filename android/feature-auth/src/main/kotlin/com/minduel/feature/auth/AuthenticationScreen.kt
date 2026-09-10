package com.minduel.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelPalette
import kotlinx.coroutines.delay

public const val AUTH_SCREEN_TAG: String = "auth-screen"

public enum class AuthenticationMode { STARTER, LOGIN, RECOVERY }

public enum class AccountSex { MALE, FEMALE, OTHER }

public enum class AccountAgeBand { AGE_18_29, AGE_30_39, AGE_40_PLUS }

public data class AuthenticationUiState(
    val mode: AuthenticationMode = AuthenticationMode.STARTER,
    val alias: String = "",
    val email: String = "",
    val token: String = "",
    val password: String = "",
    val verificationCode: String = "",
    val challengeId: String? = null,
    val codeEmail: String? = null,
    val sex: AccountSex? = null,
    val ageBand: AccountAgeBand? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val cooldownUntilEpochMillis: Long? = null,
)

@Composable
public fun AuthenticationScreen(
    state: AuthenticationUiState,
    onModeChange: (AuthenticationMode) -> Unit,
    onAliasChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSexChange: (AccountSex) -> Unit,
    onAgeChange: (AccountAgeBand) -> Unit,
    onSendCode: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var providerDialog by rememberSaveable { mutableStateOf(false) }
    var passwordVisible by rememberSaveable(state.mode) { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val submit = {
        focus.clearFocus()
        onSubmit()
    }
    val cooldown by produceState(0L, state.cooldownUntilEpochMillis) {
        do {
            value = (((state.cooldownUntilEpochMillis ?: 0L) - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L
            if (value > 0L) delay(250)
        } while (value > 0L)
    }
    BoxWithConstraints(modifier.fillMaxSize().background(AccountCardColor).testTag(AUTH_SCREEN_TAG)) {
        val pageWidth = maxWidth.coerceAtMost(480.dp)
        Column(
            Modifier
                .width(pageWidth)
                .align(Alignment.TopCenter)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painterResource(R.drawable.auth_hero),
                stringResource(R.string.cd_auth_hero),
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(
                            pageWidth * 0.535f * 1.3f,
                        ).padding(start = pageWidth * 0.014f, end = pageWidth * 0.014f, top = 18.dp),
                alignment = Alignment.BottomCenter,
            )
            Column(
                Modifier
                    .padding(horizontal = pageWidth * 0.062f)
                    .offset(y = (-6).dp)
                    .fillMaxWidth()
                    .shadow(9.dp, RoundedCornerShape(42.dp))
                    .background(AccountCardColor, RoundedCornerShape(42.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccountTab(
                        stringResource(R.string.auth_login),
                        state.mode == AuthenticationMode.LOGIN,
                        !state.busy,
                        Modifier.weight(1f),
                    ) {
                        onModeChange(AuthenticationMode.LOGIN)
                    }
                    AccountTab(
                        stringResource(
                            if (state.mode ==
                                AuthenticationMode.RECOVERY
                            ) {
                                R.string.auth_recovery
                            } else {
                                R.string.auth_starter
                            },
                        ),
                        state.mode != AuthenticationMode.LOGIN,
                        !state.busy,
                        Modifier.weight(1f),
                    ) { onModeChange(AuthenticationMode.STARTER) }
                }
                if (state.mode == AuthenticationMode.STARTER) {
                    AccountField(
                        state.alias,
                        onAliasChange,
                        stringResource(R.string.auth_name),
                        "auth-name",
                        state.busy,
                        icon = R.drawable.auth_user,
                        keyboardType = KeyboardType.Text,
                    )
                }
                AccountField(
                    state.email,
                    onEmailChange,
                    stringResource(R.string.auth_email),
                    "auth-email",
                    state.busy,
                    keyboardType = KeyboardType.Email,
                    trailing =
                        if (state.mode != AuthenticationMode.LOGIN) {
                            (
                                {
                                    SmallAccountButton(
                                        if (cooldown >
                                            0L
                                        ) {
                                            stringResource(R.string.auth_cooldown, cooldown)
                                        } else {
                                            stringResource(R.string.auth_send_code)
                                        },
                                        !state.busy && cooldown == 0L,
                                        "auth-send-code",
                                        onSendCode,
                                    )
                                }
                            )
                        } else {
                            null
                        },
                )
                if (state.mode != AuthenticationMode.LOGIN) {
                    AccountField(
                        state.verificationCode,
                        onCodeChange,
                        stringResource(R.string.auth_code),
                        "auth-code",
                        state.busy,
                        icon = R.drawable.auth_protection,
                        keyboardType = KeyboardType.Number,
                    )
                }
                AccountField(
                    state.password,
                    onPasswordChange,
                    stringResource(if (state.mode == AuthenticationMode.LOGIN) R.string.auth_password else R.string.auth_new_password),
                    "auth-password",
                    state.busy,
                    keyboardType = KeyboardType.Password,
                    transformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    onDone = submit,
                    trailing = {
                        val toggleLabel = stringResource(if (passwordVisible) R.string.auth_hide_password else R.string.auth_show_password)
                        Image(
                            painterResource(R.drawable.auth_password),
                            toggleLabel,
                            Modifier
                                .size(
                                    44.dp,
                                ).clickable(enabled = !state.busy, role = Role.Button) { passwordVisible = !passwordVisible },
                        )
                    },
                )
                if (state.mode == AuthenticationMode.STARTER) {
                    AccountChoices(
                        stringResource(R.string.auth_sex),
                        AccountSex.entries.toList(),
                        state.sex,
                        !state.busy,
                        "auth-sex",
                        onSexChange,
                    ) {
                        stringResource(
                            when (it) {
                                AccountSex.MALE -> R.string.auth_male
                                AccountSex.FEMALE -> R.string.auth_female
                                AccountSex.OTHER -> R.string.auth_other
                            },
                        )
                    }
                    AccountChoices(
                        stringResource(R.string.auth_age),
                        AccountAgeBand.entries.toList(),
                        state.ageBand,
                        !state.busy,
                        "auth-age",
                        onAgeChange,
                    ) {
                        stringResource(
                            when (it) {
                                AccountAgeBand.AGE_18_29 -> R.string.auth_age_18
                                AccountAgeBand.AGE_30_39 -> R.string.auth_age_30
                                AccountAgeBand.AGE_40_PLUS -> R.string.auth_age_40
                            },
                        )
                    }
                }
                state.message?.let {
                    Text(
                        it,
                        color = if (state.isError) Color(0xFFB3261E) else MinduelPalette.DarkGreen,
                        fontSize = 14.sp,
                        modifier =
                            Modifier.fillMaxWidth().testTag("auth-feedback").semantics {
                                liveRegion =
                                    LiveRegionMode.Polite
                            },
                    )
                }
                AccountPrimaryButton(
                    stringResource(
                        if (state.busy) {
                            R.string.auth_working
                        } else {
                            when (state.mode) {
                                AuthenticationMode.STARTER -> R.string.auth_create
                                AuthenticationMode.LOGIN -> R.string.auth_login_button
                                AuthenticationMode.RECOVERY -> R.string.auth_reset_password
                            }
                        },
                    ),
                    !state.busy,
                    "auth-submit",
                    submit,
                )
                if (state.mode == AuthenticationMode.LOGIN) {
                    Text(
                        stringResource(R.string.auth_forgot_password),
                        color = MinduelPalette.PrimaryBlue,
                        fontFamily = LocalMinduelFontFamily.current,
                        fontSize = 20.sp,
                        modifier =
                            Modifier.heightIn(min = 48.dp).wrapContentHeight().clickable(enabled = !state.busy, role = Role.Button) {
                                onModeChange(AuthenticationMode.RECOVERY)
                            },
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(Modifier.weight(1f).height(3.dp).background(MinduelPalette.PrimaryBlue, RoundedCornerShape(3.dp)))
                    Text(
                        stringResource(R.string.auth_or),
                        color = MinduelPalette.PrimaryBlue,
                        fontFamily = LocalMinduelFontFamily.current,
                        fontSize = 23.sp,
                    )
                    Box(Modifier.weight(1f).height(3.dp).background(MinduelPalette.PrimaryBlue, RoundedCornerShape(3.dp)))
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val providerButtonWidth = ((maxWidth - 80.dp - 16.dp) / 2) * 1.2f
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    ) {
                        AccountProvider(
                            R.drawable.auth_google,
                            stringResource(R.string.auth_google),
                            !state.busy,
                            Modifier.width(providerButtonWidth).testTag("auth-google"),
                        ) {
                            providerDialog =
                                true
                        }
                        AccountProvider(
                            R.drawable.auth_meta,
                            stringResource(R.string.auth_meta),
                            !state.busy,
                            Modifier.width(providerButtonWidth).testTag("auth-meta"),
                        ) {
                            providerDialog =
                                true
                        }
                    }
                }
                // Real text keeps the footer readable in Arabic and by TalkBack.
                Row(
                    Modifier
                        .padding(horizontal = 16.dp)
                        .fillMaxWidth()
                        .heightIn(min = 32.dp)
                        .shadow(4.dp, RoundedCornerShape(24.dp))
                        .background(AccountCardColor, RoundedCornerShape(24.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.auth_security_caption),
                        color = MinduelPalette.PrimaryBlue,
                        fontFamily = LocalMinduelFontFamily.current,
                        fontSize = 11.7.sp,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                    Image(painterResource(R.drawable.auth_protection), null, Modifier.size(25.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
    if (providerDialog) {
        Dialog(onDismissRequest = { providerDialog = false }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, RoundedCornerShape(32.dp))
                    .background(AccountCardColor, RoundedCornerShape(32.dp))
                    .padding(24.dp)
                    .testTag("auth-coming-soon"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Text(
                    stringResource(R.string.auth_coming_soon),
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontSize = 27.sp,
                    textAlign = TextAlign.Center,
                )
                AccountPrimaryButton(stringResource(R.string.auth_ok), true, "auth-dialog-ok") { providerDialog = false }
            }
        }
    }
}

private val AccountCardColor = Color(0xFFF8F7FF)

@Composable
private fun AccountTab(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .heightIn(min = 50.dp)
            .then(if (selected) Modifier.shadow(5.dp, shape).background(AccountCardColor, shape) else Modifier)
            .selectable(selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontSize = 27.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AccountField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    tag: String,
    busy: Boolean,
    keyboardType: KeyboardType,
    icon: Int? = null,
    transformation: VisualTransformation = VisualTransformation.None,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val focus = LocalFocusManager.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 57.6.dp)
            .shadow(5.dp, RoundedCornerShape(22.dp))
            .background(AccountCardColor, RoundedCornerShape(22.dp))
            .padding(start = 24.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicTextField(
            value,
            onChange,
            enabled = !busy,
            singleLine = true,
            textStyle = TextStyle(color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontSize = 21.sp),
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction =
                        if (onDone ==
                            null
                        ) {
                            ImeAction.Next
                        } else {
                            ImeAction.Done
                        },
                ),
            keyboardActions =
                KeyboardActions(onNext = {
                    focus.moveFocus(androidx.compose.ui.focus.FocusDirection.Next)
                }, onDone = { onDone?.invoke() }),
            visualTransformation = transformation,
            cursorBrush = SolidColor(MinduelPalette.PrimaryBlue),
            modifier =
                Modifier
                    .weight(1f)
                    .padding(vertical = 9.dp)
                    .testTag(tag)
                    .semantics { contentDescription = hint },
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            hint,
                            color = MinduelPalette.PrimaryBlue,
                            fontFamily = LocalMinduelFontFamily.current,
                            fontSize = 21.sp,
                        )
                    }
                    ; inner()
                }
            },
        )
        if (trailing != null) {
            trailing()
        } else if (icon != null) {
            Image(painterResource(icon), null, Modifier.size(40.dp).padding(end = 6.dp))
        }
    }
}

@Composable
private fun SmallAccountButton(
    text: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .wrapContentHeight()
            .shadow(4.dp, RoundedCornerShape(20.dp))
            .background(AccountCardColor, RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) MinduelPalette.PrimaryBlue else MinduelPalette.PrimaryBlue.copy(alpha = 0.55f),
            fontFamily = LocalMinduelFontFamily.current,
            fontSize = 17.sp,
        )
    }
}

@Composable
private fun <T> AccountChoices(
    title: String,
    values: List<T>,
    selection: T?,
    enabled: Boolean,
    tag: String,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .shadow(5.dp, RoundedCornerShape(22.dp))
            .background(
                AccountCardColor,
                RoundedCornerShape(22.dp),
            ).padding(start = 24.dp, end = 8.dp, top = 3.dp, bottom = 3.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(
            title,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontSize = 21.sp,
            modifier = Modifier.weight(1.5f),
        )
        values.forEach { value ->
            val selected = selection == value
            val text = label(value)
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .shadow(4.dp, RoundedCornerShape(20.dp))
                    .background(if (selected) MinduelPalette.PrimaryBlue else AccountCardColor, RoundedCornerShape(20.dp))
                    .selectable(selected, enabled = enabled, role = Role.RadioButton) { onSelect(value) }
                    .testTag("$tag-$value")
                    .semantics { contentDescription = "$title: $text" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text,
                    color = if (selected) Color.White else MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun AccountPrimaryButton(
    text: String,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 59.dp)
            .shadow(5.dp, RoundedCornerShape(25.dp))
            .background(if (enabled) MinduelPalette.PrimaryBlue else Color(0xFF94ACD2), RoundedCornerShape(25.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontFamily = LocalMinduelFontFamily.current, fontSize = 27.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun AccountProvider(
    drawable: Int,
    description: String,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Image(
        painterResource(drawable),
        description,
        contentScale = ContentScale.Fit,
        modifier =
            modifier
                .aspectRatio(1.6f)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    )
}
