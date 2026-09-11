@file:Suppress("TooManyFunctions", "ktlint:standard:function-naming")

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.model.LocalizedTextPolicy

public const val RECONNECTING_SCREEN_TAG: String = "reconnecting-screen"
public const val BATTLE_SCREEN_TAG: String = "battle-screen"
public const val BATTLE_SCORE_SUBMIT_TAG: String = "battle-score-submit"

public enum class BattleUiPhase { NEGOTIATION, QUESTION, ANSWER, SCORING, REVEAL, FAIRNESS, DISCUSSION, ROUND_READY, WAITING }

public data class CompetitionChoiceUi(
    val id: String,
    val title: String,
)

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
    val scoringGuidance: String = "",
    val roundNumber: Int = 1,
    val remaining: String = "",
    val phase: BattleUiPhase = BattleUiPhase.WAITING,
    val speakerSeat: String? = null,
    val competitionOptions: List<CompetitionChoiceUi> = emptyList(),
    val competitionOptionSetVersion: Long? = null,
    val selectedCompetitionId: String? = null,
    val answerStarted: Boolean = false,
    val answerCompleted: Boolean = false,
    val selectedScore: Int? = null,
    val scoreAccepted: Boolean = false,
    val receivedScore: Int? = null,
    val receivedScoreId: String? = null,
    val selectedFairness: Boolean? = null,
    val fairnessAccepted: Boolean = false,
    val discussionReady: Boolean = false,
    val nextRoundReady: Boolean = false,
    val muted: Boolean = true,
    val microphonePublished: Boolean = false,
    val opponentAudioSubscribed: Boolean = false,
    val mediaConnection: String = "DISCONNECTED",
    val audioRoute: String = "NONE",
    val mediaQuality: String = "UNKNOWN",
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
): Unit =
    Column(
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
@Suppress("LongMethod") // Authoritative phase sections remain visible in one screen composition.
public fun BattleScreen(
    state: BattleUiState,
    onScoreSelected: (Int) -> Unit,
    onSubmitScore: () -> Unit,
    onCompetitionVote: (String) -> Unit,
    onAnswerStart: () -> Unit,
    onAnswerComplete: () -> Unit,
    onFairness: (Boolean) -> Unit,
    onDiscussionReady: () -> Unit,
    onNextRoundReady: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
    onMuteToggle: () -> Unit,
    onAudioRouteToggle: () -> Unit,
    onLeave: () -> Unit,
    onEmergencyExit: () -> Unit,
    modifier: Modifier = Modifier,
): Unit {
    var scoreSubmissionLatched by remember(state.roundNumber) {
        mutableStateOf(state.scoreAccepted || state.submitting)
    }
    if (state.scoreAccepted || state.submitting) scoreSubmissionLatched = true

    Column(
        modifier
            .fillMaxSize()
            .background(MinduelPalette.Background)
            .verticalScroll(rememberScrollState())
            .testTag(BATTLE_SCREEN_TAG)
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
                Text(
                    "  ${state.remaining}",
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
            }
            NumberSelector(selected = state.roundNumber, onSelected = {}, enabled = false)
        }
        BattleControlsCard(
            muted = state.muted,
            onReport = onReport,
            onLeave = onLeave,
            onBlock = onBlock,
            onMuteToggle = onMuteToggle,
            onAudioRouteToggle = onAudioRouteToggle,
            onEmergencyExit = onEmergencyExit,
        )
        Box(Modifier.testTag("battle-media-${state.mediaConnection.lowercase()}")) {
            Box(Modifier.testTag("battle-video-not-published")) {
                Box(
                Modifier.testTag(
                    if (state.opponentAudioSubscribed) "battle-remote-audio-subscribed" else "battle-remote-audio-pending",
                ),
                ) {
                    Box(
                        Modifier.testTag(
                            if (state.microphonePublished) "battle-microphone-published" else "battle-microphone-not-published",
                        ),
                    ) {
                        Text(
                            stringResource(R.string.battle_media_state, state.mediaConnection, state.audioRoute, state.mediaQuality),
                            color = MinduelPalette.Ink,
                            fontFamily = LocalMinduelFontFamily.current,
                            fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("battle-audio-route-${state.audioRoute.lowercase()}"),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        BattlePhaseActions(
            state,
            onCompetitionVote,
            onAnswerStart,
            onAnswerComplete,
            onFairness,
            onDiscussionReady,
            onNextRoundReady,
        )
        if (state.phase == BattleUiPhase.SCORING || state.scoreAccepted) {
            BattleCard {
                LabelPill(R.drawable.battle_icon_09, stringResource(R.string.battle_score_title, state.roundNumber))
                NumberSelector(state.selectedScore, onScoreSelected, !state.submitting && !state.scoreAccepted)
                Box(
                    Modifier
                        .padding(top = 10.dp)
                        .fillMaxWidth()
                        .height(62.dp)
                        .minduelElevation(6.dp, RoundedCornerShape(30.dp))
                        .background(MinduelPalette.PrimaryBlue, RoundedCornerShape(30.dp))
                        .testTag(BATTLE_SCORE_SUBMIT_TAG)
                        .clickable(
                            enabled =
                                state.selectedScore != null &&
                                    !state.submitting &&
                                    !state.scoreAccepted &&
                                    !scoreSubmissionLatched,
                            role = Role.Button,
                            onClick = {
                                scoreSubmissionLatched = true
                                onSubmitScore()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(if (state.scoreAccepted) R.string.battle_score_locked else R.string.battle_submit_score),
                        color = Color.White,
                        fontFamily = LocalMinduelFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        fontSize = 27.sp,
                    )
                }
                if (state.message != null) {
                    Text(
                        state.message,
                        color = Color(0xFFB3261E),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
@Suppress("CyclomaticComplexMethod", "LongMethod") // Exhaustive server phase rendering is intentionally centralized.
private fun BattlePhaseActions(
    state: BattleUiState,
    onCompetitionVote: (String) -> Unit,
    onAnswerStart: () -> Unit,
    onAnswerComplete: () -> Unit,
    onFairness: (Boolean) -> Unit,
    onDiscussionReady: () -> Unit,
    onNextRoundReady: () -> Unit,
) {
    BattleCard {
        Text(
            stringResource(R.string.battle_phase, stringResource(state.phase.labelRes())),
            color = MinduelPalette.PrimaryBlue,
            fontWeight = FontWeight.Bold,
        )
        if (state.scoringGuidance.isNotBlank()) {
            Text(state.scoringGuidance, color = MinduelPalette.Ink, modifier = Modifier.padding(top = 6.dp))
        }
        when (state.phase) {
            BattleUiPhase.NEGOTIATION ->
                state.competitionOptions.forEachIndexed { index, option ->
                    OutlinedButton(
                        onClick = { onCompetitionVote(option.id) },
                        enabled = state.selectedCompetitionId == null,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("battle-competition-option-$index"),
                    ) { Text(option.title) }
                }
            BattleUiPhase.ANSWER -> {
                Text(stringResource(R.string.battle_speaker, state.speakerSeat.orEmpty()))
                Button(
                    onClick = if (state.answerStarted) onAnswerComplete else onAnswerStart,
                    enabled = !state.answerCompleted,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("battle-answer-action"),
                ) {
                    Text(
                        stringResource(
                            when {
                                state.answerCompleted -> R.string.battle_answer_completed
                                state.answerStarted -> R.string.battle_complete_answer
                                else -> R.string.battle_start_answer
                            },
                        ),
                    )
                }
            }
            BattleUiPhase.REVEAL, BattleUiPhase.FAIRNESS -> {
                Text(
                    stringResource(R.string.battle_received_score, state.receivedScore ?: 0),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("battle-score-received"),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        { onFairness(true) },
                        Modifier.weight(1f).testTag("battle-fair"),
                        enabled = !state.fairnessAccepted,
                    ) { Text(stringResource(R.string.battle_fair)) }
                    OutlinedButton(
                        { onFairness(false) },
                        Modifier.weight(1f).testTag("battle-unfair"),
                        enabled = !state.fairnessAccepted,
                    ) { Text(stringResource(R.string.battle_unfair)) }
                }
                if (state.fairnessAccepted) Text(stringResource(R.string.battle_fairness_locked))
            }
            BattleUiPhase.DISCUSSION ->
                Button(
                    onDiscussionReady,
                    enabled = !state.discussionReady,
                    modifier = Modifier.fillMaxWidth().testTag("battle-discussion-ready"),
                ) { Text(stringResource(if (state.discussionReady) R.string.battle_ready_locked else R.string.battle_discussion_ready)) }
            BattleUiPhase.ROUND_READY ->
                Button(
                    onNextRoundReady,
                    enabled = !state.nextRoundReady,
                    modifier = Modifier.fillMaxWidth().testTag("battle-next-round-ready"),
                ) { Text(stringResource(if (state.nextRoundReady) R.string.battle_ready_locked else R.string.battle_next_round_ready)) }
            BattleUiPhase.QUESTION, BattleUiPhase.SCORING, BattleUiPhase.WAITING ->
                Text(stringResource(R.string.battle_waiting_server), color = MinduelPalette.Ink)
        }
    }
}

@Composable
private fun ReconnectActions(
    state: ReconnectingUiState,
    onRetry: () -> Unit,
    onMainScreen: () -> Unit,
) {
    if (state.message != null) {
        Text(
            state.message,
            color = Color(0xFFB3261E),
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(8.dp),
        )
    }
    Image(
        painterResource(R.drawable.battle_retry_button),
        stringResource(R.string.battle_retry),
        Modifier
            .fillMaxWidth()
            .height(80.dp)
            .padding(top = 10.dp)
            .clickable(enabled = !state.retrying, role = Role.Button, onClick = onRetry),
        contentScale = ContentScale.FillWidth,
    )
    Image(
        painterResource(R.drawable.battle_main_button),
        stringResource(R.string.battle_main_screen),
        Modifier
            .fillMaxWidth()
            .height(80.dp)
            .padding(top = 8.dp)
            .clickable(enabled = !state.retrying, role = Role.Button, onClick = onMainScreen),
        contentScale = ContentScale.FillWidth,
    )
}

@Composable
private fun BattleControlsCard(
    muted: Boolean,
    onReport: () -> Unit,
    onLeave: () -> Unit,
    onBlock: () -> Unit,
    onMuteToggle: () -> Unit,
    onAudioRouteToggle: () -> Unit,
    onEmergencyExit: () -> Unit,
) {
    BattleCard {
        val controls =
            listOf(
                BattleControl(R.drawable.battle_icon_06, R.string.battle_emergency_exit, "battle-emergency-exit", onEmergencyExit),
                BattleControl(R.drawable.battle_icon_07, R.string.battle_report, "battle-report", onReport),
                BattleControl(R.drawable.battle_icon_08, R.string.battle_leave, "battle-leave", onLeave),
                BattleControl(R.drawable.battle_icon_02, R.string.battle_block, "battle-block", onBlock),
                BattleControl(
                    if (muted) R.drawable.battle_icon_15 else R.drawable.battle_icon_14,
                    if (muted) R.string.battle_unmute else R.string.battle_mute,
                    if (muted) "battle-unmute" else "battle-mute",
                    onMuteToggle,
                ),
                BattleControl(R.drawable.battle_icon_10, R.string.battle_audio, "battle-audio-route-toggle", onAudioRouteToggle),
                BattleControl(R.drawable.battle_icon_11, R.string.battle_focus, "battle-focus", {}),
            )
        controls.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { control ->
                    ControlButton(control.icon, stringResource(control.description), control.testTag, control.onClick)
                }
            }
        }
    }
}

private data class BattleControl(
    @param:DrawableRes val icon: Int,
    val description: Int,
    val testTag: String,
    val onClick: () -> Unit,
)

private fun battlePlayerAvatar(avatarId: String): Int =
    when (avatarId.lowercase()) {
        "a01", "avatar-a01" -> R.drawable.battle_avatar_anna
        else -> R.drawable.battle_avatar_aria
    }

@Composable
private fun BattleHeader(
    title: String,
    onBack: () -> Unit,
): Unit =
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(
                    54.dp,
                ).minduelElevation(7.dp, CircleShape)
                .background(MinduelPalette.Card, CircleShape)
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
private fun BattlePlayer(
    @DrawableRes avatar: Int,
    alias: String,
    rank: String,
    muted: Boolean,
    modifier: Modifier,
): Unit =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Image(
                painterResource(avatar),
                alias,
                Modifier.fillMaxWidth().clip(RoundedCornerShape(38.dp)),
                contentScale = ContentScale.FillWidth,
            )
            Image(
                painterResource(if (muted) R.drawable.battle_icon_15 else R.drawable.battle_icon_14),
                null,
                Modifier.align(Alignment.BottomStart).size(45.dp),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .minduelElevation(
                    7.dp,
                    RoundedCornerShape(28.dp),
                ).background(MinduelPalette.Card, RoundedCornerShape(28.dp))
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                alias,
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 35.sp,
            )
            Text(
                rank.ifBlank {
                    stringResource(R.string.battle_player_rank)
                },
                color = MinduelPalette.Ink,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
    }

@Composable
private fun BattleCard(content: @Composable () -> Unit): Unit =
    Column(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
            .padding(14.dp),
    ) { content() }

@Composable
private fun LabelPill(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier = Modifier,
): Unit =
    Row(
        modifier
            .minduelElevation(
                5.dp,
                RoundedCornerShape(24.dp),
            ).background(MinduelPalette.Card, RoundedCornerShape(24.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(icon), null, Modifier.size(27.dp))
        Text(
            text,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            modifier = Modifier.padding(start = 6.dp),
        )
    }

@Composable
private fun NumberSelector(
    selected: Int?,
    onSelected: (Int) -> Unit,
    enabled: Boolean,
): Unit =
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (number in 1..10) {
            Box(
                Modifier
                    .size(48.dp)
                    .minduelElevation(4.dp, CircleShape)
                    .background(if (number == selected) MinduelPalette.PrimaryBlue else MinduelPalette.Card, CircleShape)
                    .testTag(if (enabled) "battle-score-$number" else "battle-round-$number")
                    .semantics {
                        this.selected = number == selected
                        stateDescription = LocalizedTextPolicy.integer(number)
                    }
                    .clickable(enabled = enabled, role = Role.Button) { onSelected(number) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    LocalizedTextPolicy.integer(number),
                    color =
                        if (number ==
                            selected
                        ) {
                            Color.White
                        } else {
                            MinduelPalette.PrimaryBlue
                        },
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
            }
        }
    }

@Composable
private fun ControlButton(
    @DrawableRes icon: Int,
    description: String,
    testTag: String,
    onClick: () -> Unit,
): Unit =
    Box(
        Modifier
            .size(72.dp)
            .minduelElevation(5.dp, RoundedCornerShape(22.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(22.dp))
            .testTag(testTag)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Image(painterResource(icon), description, Modifier.size(54.dp), contentScale = ContentScale.Fit) }

private fun BattleUiPhase.labelRes(): Int = when (this) {
    BattleUiPhase.NEGOTIATION -> R.string.battle_phase_negotiation
    BattleUiPhase.QUESTION -> R.string.battle_phase_question
    BattleUiPhase.ANSWER -> R.string.battle_phase_answer
    BattleUiPhase.SCORING -> R.string.battle_phase_scoring
    BattleUiPhase.REVEAL -> R.string.battle_phase_reveal
    BattleUiPhase.FAIRNESS -> R.string.battle_phase_fairness
    BattleUiPhase.DISCUSSION -> R.string.battle_phase_discussion
    BattleUiPhase.ROUND_READY -> R.string.battle_phase_ready
    BattleUiPhase.WAITING -> R.string.battle_phase_waiting
}

@Composable
private fun BattleNavigation(): Unit =
    Row(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(MinduelPalette.Card)
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            R.drawable.battle_nav_01,
            R.drawable.battle_nav_02,
            R.drawable.battle_nav_03,
            R.drawable.battle_nav_04,
            R.drawable.battle_nav_05,
        ).forEachIndexed {
            index,
            icon,
            ->
            Box(
                Modifier.size(if (index == 0) 50.dp else 38.dp).then(
                    if (index == 0) Modifier.minduelElevation(5.dp, CircleShape).background(MinduelPalette.Card, CircleShape) else Modifier,
                ),
                contentAlignment = Alignment.Center,
            ) { Image(painterResource(icon), null, Modifier.size(if (index == 0) 42.dp else 34.dp)) }
        }
    }
