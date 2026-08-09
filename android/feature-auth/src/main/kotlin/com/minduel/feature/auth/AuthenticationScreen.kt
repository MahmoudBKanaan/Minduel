package com.minduel.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelBrand
import com.minduel.core.designsystem.MinduelPalette

public const val AUTH_SCREEN_TAG: String = "auth-screen"

public enum class AuthenticationMode { STARTER, LOGIN, RECOVERY }

public data class AuthenticationUiState(
    val mode: AuthenticationMode = AuthenticationMode.STARTER,
    val alias: String = "",
    val email: String = "",
    val token: String = "",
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
    onTokenChange: (String) -> Unit,
    onSendLink: () -> Unit,
    onSubmit: () -> Unit,
    onGoogle: () -> Unit,
    onPasskey: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MinduelPalette.Background)
                .verticalScroll(rememberScrollState())
                .testTag(AUTH_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.mode == AuthenticationMode.LOGIN) {
            MinduelBrand(
                horizontal = true,
                logoSize = 86.dp,
                wordmarkSize = 48.sp,
                taglineSize = 18.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Image(
            painterResource(R.drawable.auth_hero),
            stringResource(R.string.cd_auth_hero),
            contentScale = ContentScale.FillWidth,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(
                        if (state.mode ==
                            AuthenticationMode.LOGIN
                        ) {
                            164.dp
                        } else {
                            210.dp
                        },
                    ).padding(horizontal = 28.dp),
        )
        AuthenticationCard(
            state = state,
            onModeChange = onModeChange,
            onAliasChange = onAliasChange,
            onEmailChange = onEmailChange,
            onTokenChange = onTokenChange,
            onSendLink = onSendLink,
            onSubmit = onSubmit,
            onGoogle = onGoogle,
            onPasskey = onPasskey,
        )
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
@Suppress("LongMethod", "LongParameterList") // Stateless M3 card keeps validation and actions visibly co-located.
private fun AuthenticationCard(
    state: AuthenticationUiState,
    onModeChange: (AuthenticationMode) -> Unit,
    onAliasChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onSendLink: () -> Unit,
    onSubmit: () -> Unit,
    onGoogle: () -> Unit,
    onPasskey: () -> Unit,
) {
    val cooldownSeconds by produceState(0L, state.cooldownUntilEpochMillis) {
        while (true) {
            value = ((state.cooldownUntilEpochMillis ?: 0L) - System.currentTimeMillis()).coerceAtLeast(0L) / 1_000L
            if (value == 0L) break
            delay(1_000L)
        }
    }
    Column(
        modifier =
            Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(36.dp))
                .background(MinduelPalette.Card, RoundedCornerShape(36.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AuthTabs(state.mode, onModeChange)
        if (state.mode == AuthenticationMode.STARTER) {
            AuthField(state.alias, onAliasChange, stringResource(R.string.auth_alias), R.drawable.auth_user, KeyboardType.Text)
        }
        AuthField(
            state.email,
            onEmailChange,
            stringResource(R.string.auth_email),
            R.drawable.auth_user,
            KeyboardType.Email,
            if (cooldownSeconds > 0) stringResource(R.string.auth_cooldown, cooldownSeconds) else stringResource(R.string.auth_send_link),
            onSendLink,
            cooldownSeconds == 0L && !state.busy,
        )
        AuthField(state.token, onTokenChange, stringResource(R.string.auth_token), R.drawable.auth_credential, KeyboardType.Text)
        AuthenticationInfo(mode = state.mode)
        if (state.message != null) {
            Text(
                state.message,
                color = if (state.isError) Color(0xFFB3261E) else MinduelPalette.DarkGreen,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        PrimaryButton(
            text =
                when (state.mode) {
                    AuthenticationMode.STARTER -> stringResource(R.string.auth_create)
                    AuthenticationMode.LOGIN -> stringResource(R.string.auth_login_button)
                    AuthenticationMode.RECOVERY -> stringResource(R.string.auth_recover_button)
                },
            enabled = !state.busy,
            onClick = onSubmit,
        )
        RecoveryButton(mode = state.mode, onModeChange = onModeChange)
        DividerTitle(stringResource(R.string.auth_or))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ProviderButton(R.drawable.auth_google, stringResource(R.string.auth_google), onGoogle)
            ProviderButton(R.drawable.auth_passkey, stringResource(R.string.auth_passkey), onPasskey)
        }
        Image(
            painterResource(R.drawable.auth_encryption_card),
            contentDescription = stringResource(R.string.auth_encryption),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().height(42.dp),
        )
    }
}

@Composable
private fun AuthenticationInfo(mode: AuthenticationMode) {
    if (mode == AuthenticationMode.STARTER) {
        InfoRow(stringResource(R.string.auth_no_password), stringResource(R.string.auth_no_password_body))
        InfoRow(stringResource(R.string.auth_adult_confirmed), null)
        InfoRow(stringResource(R.string.auth_matching_optional), null)
    } else if (mode == AuthenticationMode.RECOVERY) {
        InfoRow(stringResource(R.string.auth_no_password), stringResource(R.string.auth_no_password_body))
    }
}

@Composable
private fun RecoveryButton(
    mode: AuthenticationMode,
    onModeChange: (AuthenticationMode) -> Unit,
) {
    if (mode == AuthenticationMode.LOGIN) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .shadow(5.dp, RoundedCornerShape(28.dp))
                .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
                .clickable { onModeChange(AuthenticationMode.RECOVERY) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.auth_forgot),
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
            )
        }
    }
}

@Composable
private fun AuthTabs(
    mode: AuthenticationMode,
    onModeChange: (AuthenticationMode) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        TabText(stringResource(R.string.auth_login), mode == AuthenticationMode.LOGIN) { onModeChange(AuthenticationMode.LOGIN) }
        val secondary =
            if (mode ==
                AuthenticationMode.RECOVERY
            ) {
                stringResource(R.string.auth_recovery)
            } else {
                stringResource(R.string.auth_starter)
            }
        TabText(secondary, mode != AuthenticationMode.LOGIN) {
            onModeChange(
                if (mode ==
                    AuthenticationMode.RECOVERY
                ) {
                    AuthenticationMode.RECOVERY
                } else {
                    AuthenticationMode.STARTER
                },
            )
        }
    }
}

@Composable
private fun TabText(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .width(
                145.dp,
            ).height(
                50.dp,
            ).then(
                if (selected) {
                    Modifier
                        .shadow(
                            5.dp,
                            RoundedCornerShape(22.dp),
                        ).background(MinduelPalette.Card, RoundedCornerShape(22.dp))
                } else {
                    Modifier
                },
            ).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 28.sp,
        )
    }
}

@Composable
@Suppress("LongMethod") // One semantic input row owns its icon, action, and focus treatment.
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    icon: Int,
    keyboardType: KeyboardType,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    actionEnabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(
                50.dp,
            ).shadow(5.dp, RoundedCornerShape(26.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(26.dp))
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            textStyle =
                androidx.compose.ui.text.TextStyle(
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                ),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            cursorBrush = SolidColor(MinduelPalette.PrimaryBlue),
            modifier = Modifier.weight(1f),
            singleLine = true,
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        hint,
                        color = MinduelPalette.PrimaryBlue,
                        fontFamily = LocalMinduelFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                    )
                }
                inner()
            },
        )
        if (actionText != null && onAction != null) {
            Text(
                actionText,
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                modifier =
                    Modifier
                        .shadow(
                            3.dp,
                            RoundedCornerShape(20.dp),
                        ).background(
                            MinduelPalette.Card,
                            RoundedCornerShape(20.dp),
                        ).clickable(enabled = actionEnabled, onClick = onAction)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        } else {
            Image(
                painterResource(icon),
                if (icon ==
                    R.drawable.auth_user
                ) {
                    stringResource(R.string.cd_auth_user)
                } else {
                    stringResource(R.string.cd_auth_credential)
                },
                Modifier.size(38.dp),
            )
        }
    }
}

@Composable
private fun InfoRow(
    title: String,
    body: String?,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(
                if (body ==
                    null
                ) {
                    42.dp
                } else {
                    54.dp
                },
            ).shadow(
                4.dp,
                RoundedCornerShape(24.dp),
            ).background(MinduelPalette.Card, RoundedCornerShape(24.dp))
            .padding(horizontal = 22.dp, vertical = 5.dp),
    ) {
        Text(
            title,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
        )
        if (body != null) Text(body, color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontSize = 12.sp)
    }
}

@Composable
private fun PrimaryButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(
                58.dp,
            ).shadow(
                5.dp,
                RoundedCornerShape(28.dp),
            ).background(
                if (enabled) MinduelPalette.PrimaryBlue else Color(0xFF94ACD2),
                RoundedCornerShape(28.dp),
            ).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 29.sp)
    }
}

@Composable
private fun DividerTitle(text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.width(70.dp).height(3.dp).background(MinduelPalette.PrimaryBlue, RoundedCornerShape(2.dp)))
        Text(
            text,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 23.sp,
        )
        Box(Modifier.width(70.dp).height(3.dp).background(MinduelPalette.PrimaryBlue, RoundedCornerShape(2.dp)))
    }
}

@Composable
private fun ProviderButton(
    drawable: Int,
    description: String,
    onClick: () -> Unit,
) {
    Image(
        painterResource(drawable),
        description,
        contentScale = ContentScale.FillBounds,
        modifier =
            Modifier
                .width(
                    108.dp,
                ).height(58.dp)
                .shadow(5.dp, RoundedCornerShape(28.dp))
                .clickable(role = Role.Button, onClick = onClick),
    )
}
