@file:Suppress("TooManyFunctions") // Matchmaking screens and their private M3 components form one cohesive flow.

package com.minduel.feature.matchmaking

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Duration
import java.time.OffsetDateTime
import kotlinx.coroutines.delay
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.feature.matching.R

public const val MATCH_SEARCH_SCREEN_TAG: String = "match-search-screen"
public const val MATCH_PREVIEW_SCREEN_TAG: String = "match-preview-screen"

public data class MatchSearchUiState(
    val competitionTitle: String = "",
    val competitionSummary: String = "",
    val difficulty: String = "",
    val remaining: String = "",
    val participants: Int = 0,
    val busy: Boolean = false,
    val message: String? = null,
)

public data class MatchPreviewUiState(
    val ownAlias: String = "",
    val ownAvatarId: String = "",
    val ownRank: String = "",
    val opponentAlias: String = "",
    val opponentAvatarId: String = "",
    val opponentRank: String = "",
    val leaseExpiresAt: OffsetDateTime? = null,
    val serverTimeAtReceipt: OffsetDateTime? = null,
    val responding: Boolean = false,
    val message: String? = null,
)

@Composable
public fun MatchSearchScreen(
    state: MatchSearchUiState,
    onBack: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
): Unit = Column(
    modifier.fillMaxSize().background(MinduelPalette.Background).testTag(MATCH_SEARCH_SCREEN_TAG),
) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MatchHeader(stringResource(R.string.match_searching), onBack)
        Image(
            painterResource(R.drawable.match_search_hero),
            stringResource(R.string.cd_match_search_hero),
            Modifier.fillMaxWidth(0.78f).height(170.dp),
            contentScale = ContentScale.Fit,
        )
        MinduelCard(Modifier.fillMaxWidth()) {
            Text(
                state.competitionTitle.ifBlank { stringResource(R.string.match_random_title) },
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 27.sp,
                lineHeight = 30.sp,
            )
            Text(
                state.competitionSummary.ifBlank { stringResource(R.string.match_random_summary) },
                color = MinduelPalette.Ink,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        MatchSearchDetails(state = state)
        if (state.message != null) {
            Text(
                state.message,
                color = Color(0xFFB3261E),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Image(
            painterResource(R.drawable.match_cancel_button),
            stringResource(R.string.match_cancel),
            Modifier.fillMaxWidth().height(70.dp).padding(vertical = 8.dp)
                .clickable(enabled = !state.busy, role = Role.Button, onClick = onCancel),
            contentScale = ContentScale.FillWidth,
        )
    }
    MatchNavigation()
}

@Composable
private fun MatchSearchDetails(state: MatchSearchUiState) {
    MinduelCard(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.match_search_details),
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 25.sp,
        )
        SearchDetail(R.drawable.match_detail_01, stringResource(R.string.match_status), null, status = true)
        SearchDetail(
            R.drawable.match_detail_02,
            stringResource(R.string.match_difficulty),
            state.difficulty.ifBlank { stringResource(R.string.match_adaptive) },
        )
        SearchDetail(R.drawable.match_detail_03, stringResource(R.string.match_remaining), state.remaining)
        SearchDetail(R.drawable.match_detail_04, stringResource(R.string.match_participants), state.participants.toString())
    }
}

@Composable
public fun MatchPreviewScreen(
    state: MatchPreviewUiState,
    onBack: () -> Unit,
    onReject: () -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier = Modifier,
): Unit = Column(
    modifier.fillMaxSize().background(MinduelPalette.Background).testTag(MATCH_PREVIEW_SCREEN_TAG),
) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        MatchHeader(stringResource(R.string.match_preview), onBack)
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PlayerPreview(matchPreviewAvatar(state.ownAvatarId), state.ownAlias, state.ownRank, Modifier.weight(1f))
            PlayerPreview(matchPreviewAvatar(state.opponentAvatarId), state.opponentAlias, state.opponentRank, Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(82.dp), contentAlignment = Alignment.Center) {
            PowerMedallion(78.dp)
        }
        ServerLeaseCountdown(state.leaseExpiresAt, state.serverTimeAtReceipt)
        Row(
            Modifier.fillMaxWidth().height(360.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DecisionPanel(false, onReject, !state.responding, Modifier.weight(1f))
            DecisionPanel(true, onAccept, !state.responding, Modifier.weight(1f))
        }
        if (state.message != null) Text(
            state.message,
            color = Color(0xFFB3261E),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(8.dp),
        )
    }
    MatchNavigation()
}

@Composable
private fun ServerLeaseCountdown(deadline: OffsetDateTime?, serverTime: OffsetDateTime?) {
    if (deadline == null || serverTime == null) return
    val initial = Duration.between(serverTime, deadline).seconds.coerceAtLeast(0)
    val remaining by produceState(initialValue = initial, key1 = deadline) {
        while (value > 0) {
            delay(1_000)
            value -= 1
        }
    }
    Text(
        pluralStringResource(R.plurals.match_acceptance_remaining, remaining.toInt(), remaining),
        color = MinduelPalette.PrimaryBlue,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun matchPreviewAvatar(avatarId: String): Int = when (avatarId.lowercase()) {
    "a01", "avatar-a01" -> R.drawable.match_avatar_anna
    else -> R.drawable.match_avatar_aria
}

@Composable
private fun MatchHeader(title: String, onBack: () -> Unit): Unit = Row(
    Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(
        Modifier.size(54.dp).minduelElevation(7.dp, CircleShape).background(MinduelPalette.Card, CircleShape)
            .clickable(role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) { Text("←", color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 36.sp) }
    Text(
        title,
        color = MinduelPalette.PrimaryBlue,
        fontFamily = LocalMinduelFontFamily.current,
        fontWeight = FontWeight.Bold,
        fontSize = 31.sp,
        modifier = Modifier.padding(start = 16.dp),
    )
}

@Composable
private fun MinduelCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit): Unit = Column(
    modifier.minduelElevation(8.dp, RoundedCornerShape(32.dp)).background(MinduelPalette.Card, RoundedCornerShape(32.dp)).padding(18.dp),
    content = content,
)

@Composable
private fun SearchDetail(@DrawableRes icon: Int, label: String, value: String?, status: Boolean = false): Unit = Row(
    Modifier.padding(top = 9.dp).fillMaxWidth().height(56.dp).minduelElevation(7.dp, RoundedCornerShape(28.dp))
        .background(MinduelPalette.Card, RoundedCornerShape(28.dp)).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Image(painterResource(icon), null, Modifier.size(38.dp), contentScale = ContentScale.Fit)
    Text(label, color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 21.sp, modifier = Modifier.padding(start = 10.dp).weight(1f))
    if (status) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Image(painterResource(R.drawable.match_detail_04), null, Modifier.size(34.dp))
        Image(painterResource(R.drawable.match_detail_05), null, Modifier.size(34.dp))
    } else Text(value.orEmpty(), color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 20.sp)
}

@Composable
private fun PlayerPreview(@DrawableRes avatar: Int, alias: String, rank: String, modifier: Modifier): Unit = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Image(painterResource(avatar), alias, Modifier.fillMaxWidth().clip(RoundedCornerShape(42.dp)), contentScale = ContentScale.FillWidth)
    Column(
        Modifier.fillMaxWidth().minduelElevation(7.dp, RoundedCornerShape(28.dp)).background(MinduelPalette.Card, RoundedCornerShape(28.dp)).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(alias, color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 38.sp)
        Text(rank.ifBlank { stringResource(R.string.match_player_rank) }, color = MinduelPalette.Ink, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
private fun DecisionPanel(accept: Boolean, onClick: () -> Unit, enabled: Boolean, modifier: Modifier): Unit = Box(
    modifier.fillMaxSize().testTag(if (accept) "match-accept" else "match-reject").minduelElevation(7.dp, RoundedCornerShape(42.dp))
        .background(if (accept) MinduelPalette.PrimaryBlue else Color(0xFFEA4748), RoundedCornerShape(42.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
) {
    MinduelGlyphIcon(
        glyph = if (accept) MinduelGlyph.CHECK else MinduelGlyph.CLOSE,
        contentDescription = stringResource(if (accept) R.string.match_accept else R.string.match_reject),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp).size(if (accept) 88.dp else 72.dp),
        tint = Color.White,
    )
    Text(
        stringResource(if (accept) R.string.match_accept else R.string.match_reject),
        color = Color.White,
        fontFamily = LocalMinduelFontFamily.current,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        modifier = Modifier.align(Alignment.Center).rotate(if (accept) 90f else -90f),
    )
}

@Composable
private fun PowerMedallion(size: androidx.compose.ui.unit.Dp): Unit = Box(
    Modifier.size(size).minduelElevation(7.dp, CircleShape).background(MinduelPalette.Card, CircleShape),
    contentAlignment = Alignment.Center,
) { Image(painterResource(R.drawable.match_power_icon), stringResource(R.string.cd_match_power), Modifier.size(size * 0.58f)) }

@Composable
private fun MatchNavigation(): Unit = Row(
    Modifier.fillMaxWidth().height(68.dp).background(MinduelPalette.Card).padding(horizontal = 22.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    listOf(R.drawable.match_nav_01, R.drawable.match_nav_02, R.drawable.match_nav_03, R.drawable.match_nav_04, R.drawable.match_nav_05).forEachIndexed { index, icon ->
        Box(
            Modifier.size(if (index == 0) 50.dp else 38.dp).then(
                if (index == 0) Modifier.minduelElevation(5.dp, CircleShape).background(MinduelPalette.Card, CircleShape) else Modifier,
            ),
            contentAlignment = Alignment.Center,
        ) { Image(painterResource(icon), null, Modifier.size(if (index == 0) 42.dp else 34.dp)) }
    }
}
