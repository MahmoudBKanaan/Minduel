package com.minduel.feature.matchmaking

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Switch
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
import com.minduel.core.designsystem.LocalMinduelFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelBottomNavigation
import com.minduel.core.designsystem.MinduelCard
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import com.minduel.core.designsystem.MinduelNavigationItem
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.designsystem.MinduelPrimaryButton
import com.minduel.core.designsystem.MinduelTopBar
import com.minduel.feature.matching.R

public const val RANDOM_MATCH_SCREEN_TAG: String = "random-match-screen"

public data class RandomMatchUiState(
    val ownAlias: String = "",
    val ownAvatarId: String = "",
    val ownRank: String? = null,
    val queueMembershipId: String? = null,
    val matchingConsent: Boolean = true,
    val microphoneReady: Boolean = false,
    val networkQuality: NetworkQuality = NetworkQuality.UNKNOWN,
    val contentBoundaries: List<String> = emptyList(),
    val estimatedWait: String? = null,
    val stopping: Boolean = false,
    val offline: Boolean = false,
    val message: String? = null,
)
public enum class NetworkQuality { UNKNOWN, POOR, FAIR, GOOD }

@Composable
public fun RandomMatchScreen(
    state: RandomMatchUiState,
    onBack: () -> Unit,
    onMatchingConsent: (Boolean) -> Unit,
    onTestMicrophone: () -> Unit,
    onManageBoundaries: () -> Unit,
    onStop: () -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    modifier: Modifier = Modifier,
): Unit = Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(RANDOM_MATCH_SCREEN_TAG)) {
    MinduelTopBar(stringResource(R.string.random_match_title), onBack)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ParticipantCard(state, Modifier.weight(1f))
            OpponentCard(Modifier.weight(1f))
        }
        MinduelCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MinduelGlyphIcon(MinduelGlyph.SEARCH, null, Modifier.size(52.dp), MinduelPalette.Teal)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(stringResource(if (state.queueMembershipId == null) R.string.random_joining else R.string.random_searching), color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 23.sp)
                    Text(stringResource(R.string.random_searching_body), color = MinduelPalette.Ink.copy(alpha = .72f), lineHeight = 20.sp)
                }
            }
        }
        MinduelCard(Modifier.fillMaxWidth()) {
            StatusRow(MinduelGlyph.CHECK, stringResource(R.string.random_consent), stringResource(if (state.matchingConsent) R.string.random_consent_on else R.string.random_consent_off)) {
                Switch(state.matchingConsent, onMatchingConsent, enabled = state.queueMembershipId == null)
            }
            StatusRow(MinduelGlyph.MICROPHONE, stringResource(R.string.random_microphone), stringResource(if (state.microphoneReady) R.string.random_ready else R.string.random_permission_needed)) {
                OutlinedButton(onTestMicrophone) { Text(stringResource(R.string.random_test_microphone)) }
            }
            StatusRow(MinduelGlyph.NETWORK, stringResource(R.string.random_network), stringResource(state.networkQuality.labelRes()))
        }
        MinduelCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.random_boundaries), color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            if (state.contentBoundaries.isEmpty()) Text(stringResource(R.string.random_no_boundaries), color = MinduelPalette.Ink.copy(alpha = .65f), modifier = Modifier.padding(vertical = 9.dp))
            else Column(Modifier.padding(vertical = 8.dp)) { state.contentBoundaries.forEach { Text("• $it", color = MinduelPalette.Teal, fontWeight = FontWeight.SemiBold) } }
            OutlinedButton(onManageBoundaries, Modifier.fillMaxWidth()) { MinduelGlyphIcon(MinduelGlyph.PRIVACY, null, Modifier.size(20.dp), MinduelPalette.Teal); Text(stringResource(R.string.random_manage_boundaries), modifier = Modifier.padding(start = 8.dp)) }
        }
        MinduelCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.random_how_title), color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.random_how_body), color = MinduelPalette.Ink.copy(alpha = .7f), fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
        }
        state.estimatedWait?.let { Text(stringResource(R.string.random_wait, it), color = MinduelPalette.Teal, fontWeight = FontWeight.Bold) }
        if (state.offline) Text(stringResource(R.string.random_offline), color = Color(0xFFB3261E), fontWeight = FontWeight.Bold)
        state.message?.let { Text(it, color = Color(0xFFB3261E), fontWeight = FontWeight.Bold) }
        MinduelPrimaryButton(stringResource(R.string.random_stop), onStop, enabled = !state.stopping && state.queueMembershipId != null, glyph = MinduelGlyph.CLOSE)
        Text(stringResource(R.string.random_privacy_note), color = MinduelPalette.Ink.copy(alpha = .55f), fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
    }
    MinduelBottomNavigation(MinduelNavigationItem.MATCH, onNavigation, listOf(stringResource(R.string.nav_discover), stringResource(R.string.nav_match), stringResource(R.string.nav_community), stringResource(R.string.nav_history), stringResource(R.string.nav_profile)))
}

@Composable
private fun ParticipantCard(state: RandomMatchUiState, modifier: Modifier): Unit = MinduelCard(modifier) {
    Image(painterResource(matchAvatar(state.ownAvatarId)), state.ownAlias, Modifier.fillMaxWidth().height(145.dp).clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.Crop)
    Text(state.ownAlias.ifBlank { stringResource(R.string.random_you) }, color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 24.sp)
    Text(state.ownRank ?: stringResource(R.string.random_rank_unavailable), fontSize = 12.sp)
}

@Composable
private fun OpponentCard(modifier: Modifier): Unit = MinduelCard(modifier) {
    Box(Modifier.fillMaxWidth().height(145.dp).background(MinduelPalette.PrimaryBlue.copy(alpha = .08f), RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) { Text("?", color = MinduelPalette.PrimaryBlue, fontSize = 72.sp, fontWeight = FontWeight.Bold) }
    Text(stringResource(R.string.random_finding), color = MinduelPalette.PrimaryBlue, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 21.sp)
    Text(stringResource(R.string.random_rank_unknown), fontSize = 12.sp)
}

@Composable
private fun StatusRow(glyph: MinduelGlyph, title: String, value: String, trailing: (@Composable () -> Unit)? = null): Unit = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(42.dp).background(MinduelPalette.Teal.copy(alpha = .09f), CircleShape), contentAlignment = Alignment.Center) { MinduelGlyphIcon(glyph, null, Modifier.size(23.dp), MinduelPalette.Teal) }
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(title, fontWeight = FontWeight.Bold); Text(value, color = MinduelPalette.Teal, fontSize = 13.sp) }
    trailing?.invoke()
}
private fun NetworkQuality.labelRes(): Int = when (this) { NetworkQuality.UNKNOWN -> R.string.random_network_unknown; NetworkQuality.POOR -> R.string.random_network_poor; NetworkQuality.FAIR -> R.string.random_network_fair; NetworkQuality.GOOD -> R.string.random_network_good }

private fun matchAvatar(avatarId: String): Int = when (avatarId.lowercase()) {
    "a01", "avatar-a01" -> R.drawable.match_avatar_anna
    else -> R.drawable.match_avatar_aria
}
