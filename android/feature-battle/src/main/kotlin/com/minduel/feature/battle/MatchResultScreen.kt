@file:Suppress("ktlint:standard:function-naming")

package com.minduel.feature.battle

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelCard
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.designsystem.MinduelPrimaryButton
import com.minduel.core.designsystem.MinduelTopBar
import com.minduel.core.designsystem.minduelElevation
import java.text.NumberFormat

public const val MATCH_RESULT_SCREEN_TAG: String = "match-result-screen"

public data class MatchResultUiState(
    val battleId: String = "",
    val outcome: MatchOutcome? = null,
    val ownAlias: String = "",
    val ownAvatarId: String = "",
    val opponentAlias: String = "",
    val opponentAvatarId: String = "",
    val status: String = "",
    val ownRawScore: Double? = null,
    val opponentRawScore: Double? = null,
    val ownStrikeTotal: Int? = null,
    val opponentStrikeTotal: Int? = null,
    val ownPenalty: Int? = null,
    val opponentPenalty: Int? = null,
    val ownAdjustedScore: Double? = null,
    val opponentAdjustedScore: Double? = null,
    val ownRoundScores: List<Int> = emptyList(),
    val opponentRoundScores: List<Int> = emptyList(),
    val experienceAward: Int = 0,
    val title: String = "",
    val loading: Boolean = false,
    val rematchSubmitting: Boolean = false,
    val message: String? = null,
) {
    public val canShare: Boolean get() = outcome != null && battleId.isNotBlank()
    public val canRematch: Boolean get() = outcome != null && !rematchSubmitting
}

public enum class MatchOutcome { WIN, LOSS, DRAW, CANCELLED }

@Composable
public fun MatchResultScreen(
    state: MatchResultUiState,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onRematch: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
): Unit =
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(MATCH_RESULT_SCREEN_TAG)) {
        MinduelTopBar(
            title = stringResource(R.string.result_title),
            onBack = onBack,
            trailing = {
                Box(
                    Modifier
                        .size(
                            48.dp,
                        ).background(MinduelPalette.Card, CircleShape)
                        .clickable(role = Role.Button, enabled = state.canShare, onClick = onShare),
                    contentAlignment = Alignment.Center,
                ) { MinduelGlyphIcon(MinduelGlyph.SHARE, stringResource(R.string.result_share), Modifier.size(25.dp)) }
            },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.outcome == null) {
                MinduelCard(Modifier.fillMaxWidth()) {
                    Text(
                        state.message ?: stringResource(if (state.loading) R.string.result_loading else R.string.result_unavailable),
                        color = if (state.message == null) MinduelPalette.Ink else Color(0xFFB3261E),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                    )
                }
            } else {
                ResultHero(state)
                AuthoritativeResultBreakdown(state)
                ScoreBreakdown(state)
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onRematch,
                enabled = state.canRematch,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(22.dp),
            ) {
                MinduelGlyphIcon(MinduelGlyph.REFRESH, null, Modifier.size(21.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.result_rematch), fontWeight = FontWeight.Bold)
            }
            MinduelPrimaryButton(stringResource(R.string.result_home), onHome, Modifier.weight(1f), glyph = MinduelGlyph.HOME)
        }
    }

@Composable
private fun AuthoritativeResultBreakdown(state: MatchResultUiState): Unit =
    MinduelCard(Modifier.fillMaxWidth()) {
        if (state.status.isNotBlank()) {
            Text(state.status, color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold)
        }
        ResultMetricRow(stringResource(R.string.result_raw_score), state.ownRawScore, state.opponentRawScore)
        ResultMetricRow(
            stringResource(R.string.result_strikes),
            state.ownStrikeTotal?.toDouble(),
            state.opponentStrikeTotal?.toDouble(),
        )
        ResultMetricRow(
            stringResource(R.string.result_penalty),
            state.ownPenalty?.toDouble(),
            state.opponentPenalty?.toDouble(),
        )
        ResultMetricRow(stringResource(R.string.result_adjusted_score), state.ownAdjustedScore, state.opponentAdjustedScore)
    }

@Composable
private fun ResultMetricRow(
    label: String,
    own: Double?,
    opponent: Double?,
): Unit =
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(own?.formatResultNumber() ?: "—", fontWeight = FontWeight.Bold)
        Text(label, color = MinduelPalette.Ink.copy(alpha = .68f))
        Text(opponent?.formatResultNumber() ?: "—", fontWeight = FontWeight.Bold)
    }

private fun Double.formatResultNumber(): String = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(this)

@Composable
@Suppress("LongMethod") // Result fields are composed together to avoid inconsistent winner/penalty projection.
private fun ResultHero(state: MatchResultUiState): Unit =
    MinduelCard(Modifier.fillMaxWidth()) {
        val ownWinner = state.outcome == MatchOutcome.WIN
        val opponentWinner = state.outcome == MatchOutcome.LOSS
        val headline =
            when (state.outcome) {
                MatchOutcome.WIN -> stringResource(R.string.result_winner, state.ownAlias)
                MatchOutcome.LOSS -> stringResource(R.string.result_winner, state.opponentAlias)
                MatchOutcome.DRAW -> stringResource(R.string.result_draw)
                MatchOutcome.CANCELLED -> stringResource(R.string.result_cancelled)
                null -> ""
            }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ResultParticipant(state.ownAlias, battleAvatar(state.ownAvatarId), ownWinner, Modifier.weight(1f))
            Column(Modifier.weight(.8f), horizontalAlignment = Alignment.CenterHorizontally) {
                MinduelGlyphIcon(
                    MinduelGlyph.TROPHY,
                    null,
                    Modifier.size(54.dp),
                    if (state.outcome ==
                        MatchOutcome.DRAW
                    ) {
                        MinduelPalette.PrimaryBlue
                    } else {
                        MinduelPalette.Yellow
                    },
                )
                Text(
                    headline,
                    color = MinduelPalette.DarkGreen,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    textAlign = TextAlign.Center,
                )
                if (state.experienceAward >
                    0
                ) {
                    Text(
                        stringResource(R.string.result_xp, state.experienceAward),
                        color = MinduelPalette.Teal,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            ResultParticipant(state.opponentAlias, battleAvatar(state.opponentAvatarId), opponentWinner, Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .minduelElevation(7.dp, RoundedCornerShape(28.dp))
                .background(MinduelPalette.PrimaryBlue.copy(alpha = .06f), RoundedCornerShape(28.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Score(state.ownAdjustedScore, ownWinner)
            Text(stringResource(R.string.result_final_score), color = MinduelPalette.Ink, fontWeight = FontWeight.Bold)
            Score(state.opponentAdjustedScore, opponentWinner)
        }
        if (state.title.isNotBlank()) {
            Text(
                state.title,
                color = MinduelPalette.PrimaryBlue,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
            )
        }
    }

@Composable
private fun ResultParticipant(
    alias: String,
    drawable: Int,
    winner: Boolean,
    modifier: Modifier,
): Unit =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painterResource(drawable),
            alias,
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
            contentScale = ContentScale.FillWidth,
        )
        Text(
            alias,
            color = if (winner) MinduelPalette.Teal else MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            maxLines = 1,
        )
        if (winner) {
            Text(
                stringResource(R.string.result_winner_badge),
                color = MinduelPalette.DarkGreen,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }

@Composable
private fun Score(
    value: Double?,
    highlighted: Boolean,
): Unit =
    Text(
        value?.let { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(it) } ?: "—",
        color = if (highlighted) MinduelPalette.Teal else MinduelPalette.Ink.copy(alpha = .65f),
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
    )

@Composable
private fun ScoreBreakdown(state: MatchResultUiState): Unit =
    MinduelCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MinduelGlyphIcon(MinduelGlyph.HISTORY, null, Modifier.size(25.dp))
            Text(
                stringResource(R.string.result_breakdown),
                color = MinduelPalette.PrimaryBlue,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        if (state.ownRoundScores.isEmpty() || state.opponentRoundScores.isEmpty()) {
            Text(
                stringResource(R.string.result_breakdown_unavailable),
                color = MinduelPalette.Ink.copy(alpha = .65f),
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            RoundScoreRow(state.ownAlias, state.ownRoundScores, MinduelPalette.Teal)
            RoundScoreRow(state.opponentAlias, state.opponentRoundScores, MinduelPalette.PrimaryBlue)
        }
    }

@Composable
private fun RoundScoreRow(
    alias: String,
    scores: List<Int>,
    color: Color,
): Unit =
    Column(Modifier.padding(top = 12.dp)) {
        Text(alias, color = color, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            scores.take(10).forEachIndexed { index, score ->
                Box(Modifier.size(30.dp).background(color.copy(alpha = .10f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("${index + 1}:$score", color = color, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

private fun battleAvatar(avatarId: String): Int =
    when (avatarId.lowercase()) {
        "a01", "avatar-a01" -> R.drawable.battle_avatar_anna
        else -> R.drawable.battle_avatar_aria
    }
