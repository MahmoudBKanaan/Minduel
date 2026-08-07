@file:Suppress("TooManyFunctions") // Cohesive battle screens use small private section composables.

package com.minduel.feature.battle

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.minduel.core.designsystem.LocalMinduelFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelPalette

public const val RECONNECTING_SCREEN_TAG: String = "reconnecting-screen"
public const val BATTLE_SCREEN_TAG: String = "battle-screen"

public data class ReconnectingUiState(
    val retrying: Boolean = false,
    val message: String? = null,
)

public data class BattleUiState(
    val ownAlias: String = "",
    val ownAvatarId: String = "",
    val ownRank: String = "",
    val opponentAlias: String = "",
    val opponentAvatarId: String = "",
    val opponentRank: String = "",
    val question: String = "",
    val roundNumber: Int = 1,
    val remaining: String = "",
    val selectedScore: Int? = null,
    val muted: Boolean = false,
    val submitting: Boolean = false,
    val message: String? = null,
)

@Composable
public fun ReconnectingScreen(
    state: ReconnectingUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onMainScreen: () -> Unit,
    modifier: Modifier = Modifier,
): Unit = Column(
    modifier.fillMaxSize().background(MinduelPalette.Background).testTag(RECONNECTING_SCREEN_TAG),
) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BattleHeader(stringResource(R.string.battle_reconnecting_title), onBack)
        Spacer(Modifier.height(70.dp))
        Image(
            painterResource(R.drawable.battle_reconnect_hero),
            stringResource(R.string.cd_battle_reconnect),
            Modifier.fillMaxWidth().height(210.dp),
            contentScale = ContentScale.Fit,
        )
        Text(
            stringResource(R.string.battle_reconnecting),
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 44.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.battle_reconnecting_body),
            color = MinduelPalette.Ink,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            listOf(1, 2, 3, 4).forEach { index ->
                Image(
                    painterResource(R.drawable.battle_reconnect_loading),
                    null,
                    Modifier.size(68.dp).padding(3.dp),
                    contentScale = ContentScale.Fit,
                )
            }
        }
        ReconnectActions(state = state, onRetry = onRetry, onMainScreen = onMainScreen)
    }
    BattleNavigation()
}

@Composable
public fun BattleScreen(
    state: BattleUiState,
    onScoreSelected: (Int) -> Unit,
    onSubmitScore: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
    onMuteToggle: () -> Unit,
    onAddFriend: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
): Unit = Column(
    modifier.fillMaxSize().background(MinduelPalette.Background).verticalScroll(rememberScrollState()).testTag(BATTLE_SCREEN_TAG)
        .padding(horizontal = 24.dp, vertical = 10.dp),
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        BattlePlayer(battlePlayerAvatar(state.ownAvatarId), state.ownAlias, state.ownRank, state.muted, Modifier.weight(1f))
        BattlePlayer(battlePlayerAvatar(state.opponentAvatarId), state.opponentAlias, state.opponentRank, false, Modifier.weight(1f))
    }
    Box(Modifier.fillMaxWidth().height(1.dp), contentAlignment = Alignment.Center) {
        Image(painterResource(R.drawable.battle_icon_16), null, Modifier.size(92.dp))
    }
    BattleCard {
        LabelPill(R.drawable.battle_icon_04, stringResource(R.string.battle_question))
        Text(
            state.question,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 23.sp,
            lineHeight = 27.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    BattleCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LabelPill(R.drawable.battle_icon_13, stringResource(R.string.battle_current_question), Modifier.weight(1f))
            Image(painterResource(R.drawable.battle_icon_01), null, Modifier.size(30.dp))
            Text("  ${state.remaining}", color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        NumberSelector(selected = state.roundNumber, onSelected = {}, enabled = false)
    }
    BattleControlsCard(
        muted = state.muted,
        onReport = onReport,
        onLeave = onLeave,
        onAddFriend = onAddFriend,
        onBlock = onBlock,
        onMuteToggle = onMuteToggle,
    )
    BattleCard {
        LabelPill(R.drawable.battle_icon_09, stringResource(R.string.battle_score_title, state.roundNumber))
        NumberSelector(state.selectedScore, onScoreSelected, !state.submitting)
        Box(
            Modifier.padding(top = 10.dp).fillMaxWidth().height(62.dp).shadow(6.dp, RoundedCornerShape(30.dp))
                .background(MinduelPalette.PrimaryBlue, RoundedCornerShape(30.dp))
                .clickable(enabled = state.selectedScore != null && !state.submitting, role = Role.Button, onClick = onSubmitScore),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.battle_submit_score), color = Color.White, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 27.sp)
        }
        if (state.message != null) Text(
            state.message,
            color = Color(0xFFB3261E),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

@Composable
private fun ReconnectActions(
    state: ReconnectingUiState,
    onRetry: () -> Unit,
    onMainScreen: () -> Unit,
) {
    if (state.message != null) Text(
        state.message,
        color = Color(0xFFB3261E),
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(8.dp),
    )
    Image(
        painterResource(R.drawable.battle_retry_button),
        stringResource(R.string.battle_retry),
        Modifier.fillMaxWidth().height(80.dp).padding(top = 10.dp)
            .clickable(enabled = !state.retrying, role = Role.Button, onClick = onRetry),
        contentScale = ContentScale.FillWidth,
    )
    Image(
        painterResource(R.drawable.battle_main_button),
        stringResource(R.string.battle_main_screen),
        Modifier.fillMaxWidth().height(80.dp).padding(top = 8.dp)
            .clickable(enabled = !state.retrying, role = Role.Button, onClick = onMainScreen),
        contentScale = ContentScale.FillWidth,
    )
}

@Composable
private fun BattleControlsCard(
    muted: Boolean,
    onReport: () -> Unit,
    onLeave: () -> Unit,
    onAddFriend: () -> Unit,
    onBlock: () -> Unit,
    onMuteToggle: () -> Unit,
) {
    BattleCard {
        val controls = listOf(
            Triple(R.drawable.battle_icon_06, R.string.battle_focus, {}),
            Triple(R.drawable.battle_icon_07, R.string.battle_report, onReport),
            Triple(R.drawable.battle_icon_08, R.string.battle_leave, onLeave),
            Triple(R.drawable.battle_icon_12, R.string.battle_add_friend, onAddFriend),
            Triple(R.drawable.battle_icon_02, R.string.battle_block, onBlock),
            Triple(
                if (muted) R.drawable.battle_icon_15 else R.drawable.battle_icon_14,
                if (muted) R.string.battle_unmute else R.string.battle_mute,
                onMuteToggle,
            ),
            Triple(R.drawable.battle_icon_10, R.string.battle_audio, {}),
            Triple(R.drawable.battle_icon_11, R.string.battle_focus, {}),
        )
        controls.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { control -> ControlButton(control.first, stringResource(control.second), control.third) }
            }
        }
    }
}

private fun battlePlayerAvatar(avatarId: String): Int = when (avatarId.lowercase()) {
    "a01", "avatar-a01" -> R.drawable.battle_avatar_anna
    else -> R.drawable.battle_avatar_aria
}

@Composable
private fun BattleHeader(title: String, onBack: () -> Unit): Unit = Row(
    Modifier.fillMaxWidth().padding(top = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(
        Modifier.size(54.dp).shadow(7.dp, CircleShape).background(MinduelPalette.Card, CircleShape).clickable(role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) { Text("←", color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 36.sp) }
    Text(title, color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 31.sp, modifier = Modifier.padding(start = 16.dp))
}

@Composable
private fun BattlePlayer(@DrawableRes avatar: Int, alias: String, rank: String, muted: Boolean, modifier: Modifier): Unit = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box {
        Image(painterResource(avatar), alias, Modifier.fillMaxWidth().clip(RoundedCornerShape(38.dp)), contentScale = ContentScale.FillWidth)
        Image(
            painterResource(if (muted) R.drawable.battle_icon_15 else R.drawable.battle_icon_14),
            null,
            Modifier.align(Alignment.BottomStart).size(45.dp),
        )
    }
    Column(
        Modifier.fillMaxWidth().shadow(5.dp, RoundedCornerShape(22.dp)).background(MinduelPalette.Card, RoundedCornerShape(22.dp)).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(alias, color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 35.sp)
        Text(rank.ifBlank { stringResource(R.string.battle_player_rank) }, color = MinduelPalette.Ink, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}

@Composable
private fun BattleCard(content: @Composable () -> Unit): Unit = Column(
    Modifier.padding(top = 10.dp).fillMaxWidth().shadow(7.dp, RoundedCornerShape(28.dp))
        .background(MinduelPalette.Card, RoundedCornerShape(28.dp)).padding(14.dp),
) { content() }

@Composable
private fun LabelPill(@DrawableRes icon: Int, text: String, modifier: Modifier = Modifier): Unit = Row(
    modifier.shadow(5.dp, RoundedCornerShape(24.dp)).background(MinduelPalette.Card, RoundedCornerShape(24.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Image(painterResource(icon), null, Modifier.size(27.dp))
    Text(text, color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(start = 6.dp))
}

@Composable
private fun NumberSelector(selected: Int?, onSelected: (Int) -> Unit, enabled: Boolean): Unit = Row(
    Modifier.fillMaxWidth().padding(top = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
) {
    for (number in 1..10) {
        Box(
            Modifier.size(31.dp).shadow(4.dp, CircleShape)
                .background(if (number == selected) MinduelPalette.PrimaryBlue else MinduelPalette.Card, CircleShape)
                .clickable(enabled = enabled, role = Role.Button) { onSelected(number) },
            contentAlignment = Alignment.Center,
        ) {
            Text(number.toString(), color = if (number == selected) Color.White else MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
private fun ControlButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit): Unit = Box(
    Modifier.size(72.dp).shadow(5.dp, RoundedCornerShape(22.dp)).background(MinduelPalette.Card, RoundedCornerShape(22.dp))
        .clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { Image(painterResource(icon), description, Modifier.size(54.dp), contentScale = ContentScale.Fit) }

@Composable
private fun BattleNavigation(): Unit = Row(
    Modifier.fillMaxWidth().height(68.dp).background(MinduelPalette.Card).padding(horizontal = 22.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    listOf(R.drawable.battle_nav_01, R.drawable.battle_nav_02, R.drawable.battle_nav_03, R.drawable.battle_nav_04, R.drawable.battle_nav_05).forEachIndexed { index, icon ->
        Box(
            Modifier.size(if (index == 0) 50.dp else 38.dp).then(
                if (index == 0) Modifier.shadow(5.dp, CircleShape).background(MinduelPalette.Card, CircleShape) else Modifier,
            ),
            contentAlignment = Alignment.Center,
        ) { Image(painterResource(icon), null, Modifier.size(if (index == 0) 42.dp else 34.dp)) }
    }
}
