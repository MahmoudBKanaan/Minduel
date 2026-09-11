@file:Suppress("TooManyFunctions") // Report and appeal screens share small, cohesive safety UI helpers.

package com.minduel.feature.safety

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import com.minduel.core.designsystem.MinduelPalette

public const val REPORT_SCREEN_TAG: String = "report-screen"
public const val APPEAL_SCREEN_TAG: String = "appeal-screen"

public enum class ReportReason { HARASSMENT, SPAM, CHEATING, IMPERSONATION, OTHER }

public data class ReportUiState(
    val battleId: String = "",
    val targetParticipantId: String = "",
    val participantAlias: String = "",
    val battleLabel: String = "",
    val selectedReason: ReportReason? = null,
    val note: String = "",
    val blockAlso: Boolean = false,
    val submitting: Boolean = false,
    val submitted: Boolean = false,
    val message: String? = null,
) {
    public val canSubmit: Boolean
        get() = selectedReason != null && targetParticipantId.isNotBlank() && !submitting && !submitted
}

public data class AppealUiState(
    val moderationActionId: String = "",
    val decisionDate: String = "",
    val reasonCategory: String = "",
    val sanction: String = "",
    val status: String = "",
    val deadline: String = "",
    val eligible: Boolean = false,
    val statement: String = "",
    val submitting: Boolean = false,
    val submitted: Boolean = false,
    val draftSaved: Boolean = false,
    val message: String? = null,
) {
    public val canSubmit: Boolean
        get() = eligible && moderationActionId.isNotBlank() && statement.isNotBlank() && !submitting && !submitted
}

@Composable
public fun ReportScreen(
    state: ReportUiState,
    onClose: () -> Unit,
    onViewBattle: () -> Unit,
    onReason: (ReportReason) -> Unit,
    onNote: (String) -> Unit,
    onBlockChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
): Unit = Column(modifier.fillMaxSize().background(Color(0xFFFBFAFF)).testTag(REPORT_SCREEN_TAG)) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ReportHeader(onClose = onClose)
        SoftCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(74.dp).background(Color(0xFFE1D9FF), CircleShape), contentAlignment = Alignment.Center) {
                    MinduelGlyphIcon(MinduelGlyph.PROFILE, null, Modifier.size(42.dp), Color(0xFF6535D9))
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(state.participantAlias, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text(state.battleLabel, color = MinduelPalette.Ink.copy(alpha = .62f), fontSize = 13.sp)
                }
                OutlinedButton(onClick = onViewBattle, enabled = state.battleId.isNotBlank()) { Text(stringResource(R.string.report_view_battle)) }
            }
        }
        Text(stringResource(R.string.report_question), fontWeight = FontWeight.Bold, fontSize = 19.sp)
        Text(stringResource(R.string.report_choose), color = MinduelPalette.Ink.copy(alpha = .62f), fontSize = 13.sp)
        ReportReason.entries.forEach { reason -> ReasonRow(reason, state.selectedReason == reason) { onReason(reason) } }
        Text(stringResource(R.string.report_note_title), fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(stringResource(R.string.report_note_body), color = MinduelPalette.Ink.copy(alpha = .62f), fontSize = 13.sp)
        OutlinedTextField(
            value = state.note,
            onValueChange = { if (it.length <= 1_000) onNote(it) },
            modifier = Modifier.fillMaxWidth().height(120.dp),
            placeholder = { Text(stringResource(R.string.report_note_hint)) },
            supportingText = { Text(stringResource(R.string.report_character_count, state.note.length, 1000)) },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .minduelElevation(7.dp, RoundedCornerShape(32.dp))
                .background(MinduelPalette.Teal.copy(alpha = .07f), RoundedCornerShape(32.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MinduelGlyphIcon(MinduelGlyph.BLOCK, null, Modifier.size(40.dp), MinduelPalette.Teal)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.report_block), fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.report_block_body), color = MinduelPalette.Ink.copy(alpha = .62f), fontSize = 12.sp)
            }
            Switch(state.blockAlso, onBlockChanged, Modifier.testTag("report-block-toggle"))
        }
        SoftCard {
            Text(stringResource(R.string.report_handling), color = Color(0xFF6535D9), fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.report_handling_body), color = MinduelPalette.Ink.copy(alpha = .68f), fontSize = 13.sp)
        }
        state.message?.let { Text(it, color = Color(0xFFB3261E), modifier = Modifier.fillMaxWidth().testTag("report-message")) }
        Spacer(Modifier.height(12.dp))
    }
    Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClose, Modifier.weight(1f).height(56.dp)) { Text(stringResource(R.string.report_cancel), fontWeight = FontWeight.Bold) }
        GradientButton(
            stringResource(R.string.report_submit),
            onSubmit,
            Modifier.weight(1f),
            enabled = state.canSubmit,
            testTag = "report-submit",
        )
    }
}

@Composable
private fun ReportHeader(onClose: () -> Unit): Unit = Row(
    Modifier.fillMaxWidth().padding(top = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(MinduelGlyph.CLOSE, stringResource(R.string.report_cancel), onClose)
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.report_title), fontWeight = FontWeight.Bold, fontSize = 25.sp)
        Text(stringResource(R.string.report_subtitle), color = MinduelPalette.Ink.copy(alpha = .62f), fontSize = 13.sp)
    }
    MinduelGlyphIcon(MinduelGlyph.PRIVACY, null, Modifier.size(35.dp), Color(0xFF6535D9))
}

@Composable
public fun AppealScreen(
    state: AppealUiState,
    onBack: () -> Unit,
    onStatement: (String) -> Unit,
    onSubmit: () -> Unit,
    onSaveDraft: () -> Unit,
    onSupport: () -> Unit,
    modifier: Modifier = Modifier,
): Unit = Column(modifier.fillMaxSize().background(Color(0xFFFBFAFF)).testTag(APPEAL_SCREEN_TAG)) {
    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(MinduelGlyph.BACK, stringResource(R.string.appeal_title), onBack)
        Text(stringResource(R.string.appeal_title), Modifier.weight(1f).padding(start = 16.dp), fontWeight = FontWeight.Bold, fontSize = 27.sp)
        MinduelGlyphIcon(MinduelGlyph.HELP, null, Modifier.size(30.dp), Color(0xFF6535D9))
    }
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SoftCard {
            Text(stringResource(R.string.appeal_summary), color = Color(0xFF6535D9), fontWeight = FontWeight.Bold, fontSize = 19.sp)
            AppealDetail(stringResource(R.string.appeal_decision_date), state.decisionDate)
            AppealDetail(stringResource(R.string.appeal_reason), state.reasonCategory)
            AppealDetail(stringResource(R.string.appeal_sanction), state.sanction)
            AppealDetail(stringResource(R.string.appeal_status), state.status)
            AppealDetail(stringResource(R.string.appeal_deadline), state.deadline)
        }
        Text(stringResource(R.string.appeal_statement), fontWeight = FontWeight.Bold, fontSize = 19.sp)
        Text(stringResource(R.string.appeal_statement_body), color = MinduelPalette.Ink.copy(alpha = .68f))
        OutlinedTextField(
            state.statement,
            { if (it.length <= 2_000) onStatement(it) },
            Modifier.fillMaxWidth().height(170.dp),
            placeholder = { Text(stringResource(R.string.appeal_statement_hint)) },
            supportingText = { Text(stringResource(R.string.report_character_count, state.statement.length, 2000)) },
        )
        InfoBand(MinduelGlyph.PRIVACY, stringResource(R.string.appeal_evidence), stringResource(R.string.appeal_evidence_body), MinduelPalette.Teal)
        InfoBand(MinduelGlyph.PEOPLE, stringResource(R.string.appeal_review), stringResource(R.string.appeal_review_body), Color(0xFF6535D9))
        Text(stringResource(R.string.appeal_next), fontWeight = FontWeight.Bold, fontSize = 19.sp)
        listOf(R.string.appeal_submitted, R.string.appeal_under_review, R.string.appeal_decision).forEachIndexed { index, label ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    MinduelGlyphIcon(listOf(MinduelGlyph.SEND, MinduelGlyph.HISTORY, MinduelGlyph.CHECK)[index], null, Modifier.size(25.dp), Color(0xFF6535D9))
                }
                Text(stringResource(label), Modifier.padding(start = 14.dp), fontWeight = FontWeight.SemiBold)
            }
        }
        state.message?.let { Text(it, color = Color(0xFFB3261E)) }
    }
    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GradientButton(stringResource(R.string.appeal_submit), onSubmit, Modifier.fillMaxWidth(), state.canSubmit)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onSaveDraft, Modifier.weight(1f), enabled = !state.submitting) { Text(stringResource(R.string.appeal_save)) }
            OutlinedButton(onSupport, Modifier.weight(1f)) { Text(stringResource(R.string.appeal_support)) }
        }
    }
}

@Composable
private fun ReasonRow(reason: ReportReason, selected: Boolean, onClick: () -> Unit): Unit = Row(
    Modifier.fillMaxWidth().minduelElevation(7.dp, RoundedCornerShape(28.dp)).background(Color.White, RoundedCornerShape(28.dp))
        .clickable(role = Role.RadioButton, onClick = onClick)
        .testTag("report-reason-${reason.name.lowercase()}").padding(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(42.dp).background(reason.color().copy(alpha = .14f), CircleShape), contentAlignment = Alignment.Center) {
        MinduelGlyphIcon(reason.glyph(), null, Modifier.size(24.dp), reason.color())
    }
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(stringResource(reason.titleRes()), fontWeight = FontWeight.Bold)
        Text(stringResource(reason.bodyRes()), color = MinduelPalette.Ink.copy(alpha = .62f), fontSize = 12.sp)
    }
    RadioButton(selected, onClick)
}

@Composable
private fun SoftCard(content: @Composable ColumnScope.() -> Unit): Unit = Column(
    Modifier.fillMaxWidth().minduelElevation(8.dp, RoundedCornerShape(32.dp)).background(Color.White, RoundedCornerShape(32.dp)).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

@Composable
private fun AppealDetail(label: String, value: String): Unit = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
    Text(label, Modifier.weight(1f), color = MinduelPalette.Ink.copy(alpha = .68f))
    Text(value, fontWeight = FontWeight.Medium)
}

@Composable
private fun InfoBand(glyph: MinduelGlyph, title: String, body: String, tint: Color): Unit = Row(
    Modifier.fillMaxWidth().minduelElevation(7.dp, RoundedCornerShape(32.dp)).background(tint.copy(alpha = .07f), RoundedCornerShape(32.dp)).padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    MinduelGlyphIcon(glyph, null, Modifier.size(38.dp), tint)
    Column(Modifier.padding(start = 14.dp)) { Text(title, color = tint, fontWeight = FontWeight.Bold); Text(body, fontSize = 13.sp) }
}

@Composable
private fun IconButton(glyph: MinduelGlyph, label: String, onClick: () -> Unit): Unit = Box(
    Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { MinduelGlyphIcon(glyph, label, Modifier.size(26.dp), MinduelPalette.Ink) }

@Composable
private fun GradientButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, testTag: String? = null): Unit = Button(
    onClick,
    modifier.height(56.dp).then(if (testTag == null) Modifier else Modifier.testTag(testTag)).background(
        Brush.horizontalGradient(listOf(Color(0xFF5134E7), Color(0xFF7A2BD2))),
        RoundedCornerShape(16.dp),
    ),
    enabled = enabled,
    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
) { Text(text, color = Color.White, fontWeight = FontWeight.Bold) }

private fun ReportReason.titleRes(): Int = when (this) {
    ReportReason.HARASSMENT -> R.string.report_harassment
    ReportReason.SPAM -> R.string.report_spam
    ReportReason.CHEATING -> R.string.report_cheating
    ReportReason.IMPERSONATION -> R.string.report_impersonation
    ReportReason.OTHER -> R.string.report_other
}

private fun ReportReason.bodyRes(): Int = when (this) {
    ReportReason.HARASSMENT -> R.string.report_harassment_body
    ReportReason.SPAM -> R.string.report_spam_body
    ReportReason.CHEATING -> R.string.report_cheating_body
    ReportReason.IMPERSONATION -> R.string.report_impersonation_body
    ReportReason.OTHER -> R.string.report_other_body
}

private fun ReportReason.color(): Color = when (this) {
    ReportReason.HARASSMENT -> Color(0xFF6535D9)
    ReportReason.SPAM -> Color(0xFF0AA39A)
    ReportReason.CHEATING -> Color(0xFFFF5C52)
    ReportReason.IMPERSONATION -> Color(0xFFF4A51C)
    ReportReason.OTHER -> Color(0xFF73758C)
}

private fun ReportReason.glyph(): MinduelGlyph = when (this) {
    ReportReason.HARASSMENT -> MinduelGlyph.REPORT
    ReportReason.SPAM -> MinduelGlyph.NOTIFICATIONS
    ReportReason.CHEATING -> MinduelGlyph.BLOCK
    ReportReason.IMPERSONATION -> MinduelGlyph.PROFILE
    ReportReason.OTHER -> MinduelGlyph.MORE
}
