package com.minduel.feature.privacy

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelCard
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import com.minduel.core.designsystem.MinduelLoadingOrMessage
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.designsystem.MinduelTopBar

public const val PRIVACY_DATA_SCREEN_TAG: String = "privacy-data-screen"

public data class PrivacyDataUiState(
    val matchingEnabled: Boolean = true,
    val analyticsEnabled: Boolean = false,
    val exportStatus: String? = null,
    val deletionStatus: String? = null,
    val recentAuthenticationToken: String = "",
    val showExportDialog: Boolean = false,
    val showDeletionDialog: Boolean = false,
    val loading: Boolean = false,
    val submitting: Boolean = false,
    val message: String? = null,
)

@Composable
public fun PrivacyDataScreen(
    state: PrivacyDataUiState,
    onBack: () -> Unit,
    onMatchingChanged: (Boolean) -> Unit,
    onAnalyticsChanged: (Boolean) -> Unit,
    onShowExport: () -> Unit,
    onShowDeletion: () -> Unit,
    onDismissDialog: () -> Unit,
    onRecentAuthenticationChanged: (String) -> Unit,
    onRequestExport: () -> Unit,
    onRequestDeletion: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
): Unit {
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(PRIVACY_DATA_SCREEN_TAG)) {
        MinduelTopBar(stringResource(R.string.privacy_title), onBack, subtitle = stringResource(R.string.privacy_subtitle))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.privacy_intro), color = MinduelPalette.Ink, lineHeight = 21.sp)
            Text(stringResource(R.string.privacy_learn_more), color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold)
            MinduelCard(Modifier.fillMaxWidth()) {
                PrivacyCategory.entries.forEachIndexed { index, category -> PrivacyCategoryRow(index + 1, category) }
            }
            Text(stringResource(R.string.privacy_retention_note), color = MinduelPalette.Ink.copy(alpha = .66f), fontSize = 12.sp)
            MinduelCard(Modifier.fillMaxWidth()) {
                ConsentRow(stringResource(R.string.privacy_matching), stringResource(R.string.privacy_matching_body), state.matchingEnabled, !state.submitting, onMatchingChanged)
                ConsentRow(stringResource(R.string.privacy_analytics), stringResource(R.string.privacy_analytics_body), state.analyticsEnabled, !state.submitting, onAnalyticsChanged)
            }
            PrivacyAction(MinduelGlyph.DOWNLOAD, stringResource(R.string.privacy_download), state.exportStatus ?: stringResource(R.string.privacy_download_body), stringResource(R.string.privacy_request), "privacy-request-export", "privacy-export-status", onShowExport, !state.submitting)
            PrivacyAction(MinduelGlyph.DELETE, stringResource(R.string.privacy_delete), state.deletionStatus ?: stringResource(R.string.privacy_delete_body), stringResource(R.string.privacy_start_deletion), "privacy-request-deletion", "privacy-deletion-status", onShowDeletion, !state.submitting, destructive = true)
            MinduelLoadingOrMessage(state.loading, state.message, isError = state.message != null, onRetry = onRetry, retryLabel = stringResource(R.string.privacy_retry))
        }
    }
    if (state.showExportDialog || state.showDeletionDialog) {
        ReauthenticationDialog(state, onDismissDialog, onRecentAuthenticationChanged, if (state.showDeletionDialog) onRequestDeletion else onRequestExport)
    }
}

private enum class PrivacyCategory { IDENTITY, PROFILE, AFFINITY, BATTLES, SAFETY, TELEMETRY, ANALYTICS }

@Composable
private fun PrivacyCategoryRow(number: Int, category: PrivacyCategory): Unit = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(44.dp).background((if (number % 2 == 0) MinduelPalette.Teal else MinduelPalette.PrimaryBlue).copy(alpha = .10f), CircleShape), contentAlignment = Alignment.Center) {
        MinduelGlyphIcon(category.glyph(), null, Modifier.size(24.dp), if (number % 2 == 0) MinduelPalette.Teal else MinduelPalette.PrimaryBlue)
    }
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text("$number. ${stringResource(category.titleRes())}", fontWeight = FontWeight.Bold)
        Text(stringResource(category.bodyRes()), color = MinduelPalette.Ink.copy(alpha = .68f), fontSize = 12.sp)
    }
    Text(stringResource(category.retentionRes()), color = MinduelPalette.Ink.copy(alpha = .68f), fontSize = 11.sp)
}

@Composable
private fun ConsentRow(title: String, body: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit): Unit = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.Bold); Text(body, color = MinduelPalette.Ink.copy(alpha = .65f), fontSize = 12.sp) }
    Switch(checked, onChange, enabled = enabled)
}

@Composable
private fun PrivacyAction(glyph: MinduelGlyph, title: String, body: String, action: String, actionTag: String, statusTag: String, onClick: () -> Unit, enabled: Boolean, destructive: Boolean = false): Unit = MinduelCard(Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MinduelGlyphIcon(glyph, null, Modifier.size(34.dp), if (destructive) Color(0xFFB3261E) else MinduelPalette.PrimaryBlue)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(title, color = if (destructive) Color(0xFFB3261E) else MinduelPalette.Ink, fontWeight = FontWeight.Bold); Text(body, Modifier.testTag(statusTag), fontSize = 12.sp, color = MinduelPalette.Ink.copy(alpha = .65f)) }
        OutlinedButton(onClick, Modifier.testTag(actionTag), enabled = enabled) { Text(action, color = if (destructive) Color(0xFFB3261E) else MinduelPalette.PrimaryBlue) }
    }
}

@Composable
private fun ReauthenticationDialog(state: PrivacyDataUiState, onDismiss: () -> Unit, onTokenChanged: (String) -> Unit, onConfirm: () -> Unit): Unit = AlertDialog(
    onDismissRequest = { if (!state.submitting) onDismiss() },
    title = { Text(stringResource(if (state.showDeletionDialog) R.string.privacy_confirm_delete else R.string.privacy_confirm_export)) },
    text = {
        Column {
            Text(stringResource(R.string.privacy_reauth_body))
            OutlinedTextField(
                state.recentAuthenticationToken,
                onTokenChanged,
                Modifier.fillMaxWidth().padding(top = 12.dp).testTag("privacy-reauth-token"),
                label = { Text(stringResource(R.string.privacy_reauth_token)) },
                singleLine = true,
                enabled = !state.submitting,
                visualTransformation = PasswordVisualTransformation(),
            )
        }
    },
    confirmButton = { TextButton(onConfirm, Modifier.testTag("privacy-confirm"), enabled = state.recentAuthenticationToken.isNotBlank() && !state.submitting) { Text(stringResource(R.string.privacy_confirm)) } },
    dismissButton = { TextButton(onDismiss, enabled = !state.submitting) { Text(stringResource(R.string.privacy_cancel)) } },
)

private fun PrivacyCategory.glyph(): MinduelGlyph = when (this) { PrivacyCategory.IDENTITY -> MinduelGlyph.SECURITY; PrivacyCategory.PROFILE -> MinduelGlyph.PROFILE; PrivacyCategory.AFFINITY -> MinduelGlyph.EDUCATION; PrivacyCategory.BATTLES -> MinduelGlyph.TROPHY; PrivacyCategory.SAFETY -> MinduelGlyph.PRIVACY; PrivacyCategory.TELEMETRY -> MinduelGlyph.NETWORK; PrivacyCategory.ANALYTICS -> MinduelGlyph.HISTORY }
private fun PrivacyCategory.titleRes(): Int = when (this) { PrivacyCategory.IDENTITY -> R.string.privacy_identity; PrivacyCategory.PROFILE -> R.string.privacy_profile; PrivacyCategory.AFFINITY -> R.string.privacy_affinity; PrivacyCategory.BATTLES -> R.string.privacy_battles; PrivacyCategory.SAFETY -> R.string.privacy_safety; PrivacyCategory.TELEMETRY -> R.string.privacy_telemetry; PrivacyCategory.ANALYTICS -> R.string.privacy_optional_analytics }
private fun PrivacyCategory.bodyRes(): Int = when (this) { PrivacyCategory.IDENTITY -> R.string.privacy_identity_body; PrivacyCategory.PROFILE -> R.string.privacy_profile_body; PrivacyCategory.AFFINITY -> R.string.privacy_affinity_body; PrivacyCategory.BATTLES -> R.string.privacy_battles_body; PrivacyCategory.SAFETY -> R.string.privacy_safety_body; PrivacyCategory.TELEMETRY -> R.string.privacy_telemetry_body; PrivacyCategory.ANALYTICS -> R.string.privacy_optional_analytics_body }
private fun PrivacyCategory.retentionRes(): Int = when (this) { PrivacyCategory.IDENTITY, PrivacyCategory.PROFILE -> R.string.privacy_active; PrivacyCategory.AFFINITY, PrivacyCategory.BATTLES, PrivacyCategory.SAFETY -> R.string.privacy_24_months; PrivacyCategory.TELEMETRY, PrivacyCategory.ANALYTICS -> R.string.privacy_13_months }
