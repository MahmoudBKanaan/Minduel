package com.minduel.feature.settings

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelBottomNavigation
import com.minduel.core.designsystem.MinduelCard
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import com.minduel.core.designsystem.MinduelNavigationItem
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.designsystem.MinduelTopBar

public const val SETTINGS_SCREEN_TAG: String = "settings-screen"

public enum class SettingsDestination { LANGUAGE, NOTIFICATIONS, ACCESSIBILITY, AUDIO, PRIVACY, SESSION_SECURITY, HELP, ACCOUNT }
public enum class LegalDestination { TERMS, PRIVACY, COMMUNITY }
public data class SettingsUiState(val languageLabel: String = "", val versionName: String = "", val message: String? = null)

@Composable
public fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onDestination: (SettingsDestination) -> Unit,
    onLegal: (LegalDestination) -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    modifier: Modifier = Modifier,
): Unit = Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(SETTINGS_SCREEN_TAG)) {
    MinduelTopBar(stringResource(R.string.settings_title), onBack, subtitle = stringResource(R.string.settings_subtitle))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MinduelCard(Modifier.fillMaxWidth()) {
            SettingsDestination.entries.forEach { destination ->
                SettingsRow(
                    destination.glyph(),
                    stringResource(destination.titleRes()),
                    if (destination == SettingsDestination.LANGUAGE && state.languageLabel.isNotBlank()) state.languageLabel else stringResource(destination.subtitleRes()),
                ) { onDestination(destination) }
            }
        }
        state.message?.let { Text(it, color = MinduelPalette.Teal, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().padding(8.dp)) }
        MinduelCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).background(MinduelPalette.PrimaryBlue, CircleShape), contentAlignment = Alignment.Center) {
                    Text("M", color = androidx.compose.ui.graphics.Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.padding(start = 16.dp)) {
                    Text(stringResource(R.string.settings_app_name), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Text(stringResource(R.string.settings_adult), color = MinduelPalette.PrimaryBlue)
                    Text(state.versionName.ifBlank { stringResource(R.string.settings_version_unavailable) }, color = MinduelPalette.Ink.copy(alpha = .65f))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            LegalDestination.entries.forEach { item -> Text(stringResource(item.labelRes()), color = MinduelPalette.PrimaryBlue, fontSize = 12.sp, modifier = Modifier.clickable(role = Role.Button) { onLegal(item) }.padding(8.dp)) }
        }
    }
    MinduelBottomNavigation(MinduelNavigationItem.PROFILE, onNavigation, listOf(stringResource(R.string.nav_discover), stringResource(R.string.nav_match), stringResource(R.string.nav_community), stringResource(R.string.nav_history), stringResource(R.string.nav_profile)))
}

@Composable
private fun SettingsRow(glyph: MinduelGlyph, title: String, subtitle: String, onClick: () -> Unit): Unit = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(50.dp).background(MinduelPalette.PrimaryBlue.copy(alpha = .09f), CircleShape), contentAlignment = Alignment.Center) { MinduelGlyphIcon(glyph, null, Modifier.size(27.dp), if (glyph in setOf(MinduelGlyph.PRIVACY, MinduelGlyph.HELP)) MinduelPalette.Teal else MinduelPalette.PrimaryBlue) }
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp); Text(subtitle, color = MinduelPalette.Ink.copy(alpha = .62f), fontSize = 13.sp) }
    MinduelGlyphIcon(MinduelGlyph.CHEVRON, title, Modifier.size(20.dp), MinduelPalette.Ink.copy(alpha = .6f))
}

private fun SettingsDestination.glyph(): MinduelGlyph = when (this) { SettingsDestination.LANGUAGE -> MinduelGlyph.LANGUAGE; SettingsDestination.NOTIFICATIONS -> MinduelGlyph.NOTIFICATIONS; SettingsDestination.ACCESSIBILITY -> MinduelGlyph.ACCESSIBILITY; SettingsDestination.AUDIO -> MinduelGlyph.AUDIO; SettingsDestination.PRIVACY -> MinduelGlyph.PRIVACY; SettingsDestination.SESSION_SECURITY -> MinduelGlyph.SECURITY; SettingsDestination.HELP -> MinduelGlyph.HELP; SettingsDestination.ACCOUNT -> MinduelGlyph.ACCOUNT }
private fun SettingsDestination.titleRes(): Int = when (this) { SettingsDestination.LANGUAGE -> R.string.settings_language; SettingsDestination.NOTIFICATIONS -> R.string.settings_notifications; SettingsDestination.ACCESSIBILITY -> R.string.settings_accessibility; SettingsDestination.AUDIO -> R.string.settings_audio; SettingsDestination.PRIVACY -> R.string.settings_privacy; SettingsDestination.SESSION_SECURITY -> R.string.settings_session; SettingsDestination.HELP -> R.string.settings_help; SettingsDestination.ACCOUNT -> R.string.settings_account }
private fun SettingsDestination.subtitleRes(): Int = when (this) { SettingsDestination.LANGUAGE -> R.string.settings_language_subtitle; SettingsDestination.NOTIFICATIONS -> R.string.settings_notifications_subtitle; SettingsDestination.ACCESSIBILITY -> R.string.settings_accessibility_subtitle; SettingsDestination.AUDIO -> R.string.settings_audio_subtitle; SettingsDestination.PRIVACY -> R.string.settings_privacy_subtitle; SettingsDestination.SESSION_SECURITY -> R.string.settings_session_subtitle; SettingsDestination.HELP -> R.string.settings_help_subtitle; SettingsDestination.ACCOUNT -> R.string.settings_account_subtitle }
private fun LegalDestination.labelRes(): Int = when (this) { LegalDestination.TERMS -> R.string.settings_terms; LegalDestination.PRIVACY -> R.string.settings_privacy_policy; LegalDestination.COMMUNITY -> R.string.settings_guidelines }
