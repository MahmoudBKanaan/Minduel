@file:Suppress("TooManyFunctions") // Three cohesive profile screens share narrowly scoped private UI helpers.

package com.minduel.feature.profile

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelBottomNavigation
import com.minduel.core.designsystem.MinduelCard
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import com.minduel.core.designsystem.MinduelLoadingOrMessage
import com.minduel.core.designsystem.MinduelNavigationItem
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.designsystem.MinduelPrimaryButton
import com.minduel.core.designsystem.MinduelTopBar
import com.minduel.core.designsystem.minduelElevation

public const val PROFILE_OVERVIEW_SCREEN_TAG: String = "profile-overview-screen"
public const val FRIENDS_SCREEN_TAG: String = "friends-screen"
public const val FRIEND_PROFILE_SCREEN_TAG: String = "friend-profile-screen"

public data class ProfileOverviewUiState(
    val alias: String = "",
    val avatarId: String = "",
    val language: String = "",
    val title: String? = null,
    val experience: Long? = null,
    val wins: Int? = null,
    val battles: Int? = null,
    val fairPlayPercent: Int? = null,
    val selfDescription: String? = null,
    val countryBand: String? = null,
    val education: String? = null,
    val interests: List<String> = emptyList(),
    val selfDescriptionPublic: Boolean = false,
    val countryBandPublic: Boolean = false,
    val educationPublic: Boolean = false,
    val interestsPublic: Boolean = false,
    val interestsUsedForMatching: Boolean = false,
    val loading: Boolean = false,
    val message: String? = null,
)

public data class FriendSummary(
    val participantId: String,
    val alias: String,
    val avatarId: String,
    val title: String?,
    val availability: FriendAvailability,
    val languages: List<String>,
    val interests: List<String>,
)

public enum class FriendAvailability { AVAILABLE, BUSY, UNAVAILABLE }

public data class FriendsUiState(
    val items: List<FriendSummary> = emptyList(),
    val selectedTab: FriendsTab = FriendsTab.FRIENDS,
    val query: String = "",
    val loading: Boolean = false,
    val message: String? = null,
)

public enum class FriendsTab { FRIENDS, AVAILABLE, INVITATIONS }

public data class FriendProfileUiState(
    val friend: FriendSummary? = null,
    val bio: String? = null,
    val level: Int? = null,
    val experience: Long? = null,
    val completedTogether: Int? = null,
    val menuExpanded: Boolean = false,
    val submitting: Boolean = false,
    val message: String? = null,
)

@Composable
@Suppress("LongMethod") // Profile permissions and fields render from one authoritative projection.
public fun ProfileOverviewScreen(
    state: ProfileOverviewUiState,
    onBack: () -> Unit,
    onEditAlias: () -> Unit,
    onVisibilityChange: (ProfileField, Boolean) -> Unit,
    onUseInterestsForMatching: (Boolean) -> Unit,
    onDestination: (ProfileDestination) -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
): Unit =
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(PROFILE_OVERVIEW_SCREEN_TAG)) {
        MinduelTopBar(
            stringResource(
                R.string.profile_overview_title,
            ),
            onBack,
            subtitle = stringResource(R.string.profile_identity_subtitle),
            trailing = {
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button) {
                        onDestination(ProfileDestination.SETTINGS)
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    MinduelGlyphIcon(MinduelGlyph.SETTINGS, stringResource(R.string.profile_settings), Modifier.size(27.dp))
                }
            },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.loading || state.message != null && state.alias.isBlank()) {
                MinduelLoadingOrMessage(
                    state.loading,
                    state.message,
                    isError = state.message != null,
                    onRetry = onRetry,
                    retryLabel = stringResource(R.string.profile_retry),
                )
            } else {
                ProfileHero(state, onEditAlias)
                Text(
                    stringResource(R.string.profile_about_you),
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 25.sp,
                )
                MinduelCard(Modifier.fillMaxWidth()) {
                    ProfileFieldRow(
                        ProfileField.ALIAS,
                        stringResource(R.string.profile_public_alias),
                        state.alias,
                        true,
                        onVisibilityChange,
                    )
                    ProfileFieldRow(
                        ProfileField.BIO,
                        stringResource(R.string.profile_bio),
                        state.selfDescription ?: stringResource(R.string.profile_not_set),
                        state.selfDescriptionPublic,
                        onVisibilityChange,
                    )
                    ProfileFieldRow(
                        ProfileField.REGION,
                        stringResource(R.string.profile_region),
                        state.countryBand ?: stringResource(R.string.profile_not_set),
                        state.countryBandPublic,
                        onVisibilityChange,
                    )
                    ProfileFieldRow(
                        ProfileField.EDUCATION,
                        stringResource(R.string.profile_education),
                        state.education ?: stringResource(R.string.profile_not_set),
                        state.educationPublic,
                        onVisibilityChange,
                    )
                    ProfileFieldRow(
                        ProfileField.INTERESTS,
                        stringResource(R.string.profile_interests),
                        state.interests.joinToString().ifBlank {
                            stringResource(R.string.profile_not_set)
                        },
                        state.interestsPublic,
                        onVisibilityChange,
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.profile_use_matching), modifier = Modifier.weight(1f), color = MinduelPalette.Ink)
                        Switch(state.interestsUsedForMatching, onUseInterestsForMatching)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfileShortcut(stringResource(R.string.profile_assessments), MinduelGlyph.CHECK, {
                        onDestination(ProfileDestination.ASSESSMENTS)
                    }, Modifier.weight(1f))
                    ProfileShortcut(stringResource(R.string.profile_privacy), MinduelGlyph.PRIVACY, {
                        onDestination(ProfileDestination.PRIVACY)
                    }, Modifier.weight(1f))
                    ProfileShortcut(stringResource(R.string.profile_history), MinduelGlyph.HISTORY, {
                        onDestination(ProfileDestination.HISTORY)
                    }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        MinduelBottomNavigation(MinduelNavigationItem.PROFILE, onNavigation, navigationLabels())
    }

public enum class ProfileField { ALIAS, BIO, REGION, EDUCATION, INTERESTS }

public enum class ProfileDestination { ASSESSMENTS, PRIVACY, HISTORY, SETTINGS }

@Composable
private fun ProfileHero(
    state: ProfileOverviewUiState,
    onEditAlias: () -> Unit,
): Unit =
    MinduelCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatarImage(
                state.avatarId,
                state.alias,
                Modifier.size(126.dp).clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        state.alias,
                        color = MinduelPalette.PrimaryBlue,
                        fontFamily = LocalMinduelFontFamily.current,
                        fontWeight = FontWeight.Bold,
                        fontSize = 28.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onEditAlias), contentAlignment = Alignment.Center) {
                        MinduelGlyphIcon(MinduelGlyph.EDIT, stringResource(R.string.profile_edit_alias), Modifier.size(24.dp))
                    }
                }
                Text(
                    state.title ?: stringResource(R.string.profile_title_unavailable),
                    color = MinduelPalette.Teal,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    state.experience?.let { stringResource(R.string.profile_xp, it) }
                        ?: stringResource(R.string.profile_progression_unavailable),
                    color = MinduelPalette.Ink.copy(alpha = .68f),
                    fontSize = 13.sp,
                )
                if (state.language.isNotBlank()) Text(state.language, color = MinduelPalette.PrimaryBlue, fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat(state.wins?.toString() ?: "—", stringResource(R.string.profile_wins))
            Stat(state.battles?.toString() ?: "—", stringResource(R.string.profile_battles))
            Stat(state.fairPlayPercent?.let { "$it%" } ?: "—", stringResource(R.string.profile_fair_play))
        }
    }

@Composable private fun Stat(
    value: String,
    label: String,
): Unit =
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = MinduelPalette.PrimaryBlue)
        Text(label, fontSize = 12.sp)
    }

@Composable
private fun ProfileFieldRow(
    field: ProfileField,
    label: String,
    value: String,
    visible: Boolean,
    onVisibilityChange: (ProfileField, Boolean) -> Unit,
): Unit =
    Row(
        Modifier.fillMaxWidth().padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MinduelGlyphIcon(
            when (field) {
                ProfileField.ALIAS -> MinduelGlyph.PROFILE
                ProfileField.BIO -> MinduelGlyph.EDIT
                ProfileField.REGION -> MinduelGlyph.LOCATION
                ProfileField.EDUCATION -> MinduelGlyph.EDUCATION
                ProfileField.INTERESTS -> MinduelGlyph.PEOPLE
            },
            null,
            Modifier.size(27.dp),
            MinduelPalette.Teal,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(label, fontWeight = FontWeight.Bold)
            Text(value, color = MinduelPalette.Ink.copy(alpha = .65f), fontSize = 13.sp)
        }
        Switch(checked = visible, onCheckedChange = { onVisibilityChange(field, it) }, enabled = field != ProfileField.ALIAS)
    }

@Composable
private fun ProfileShortcut(
    label: String,
    glyph: MinduelGlyph,
    onClick: () -> Unit,
    modifier: Modifier,
): Unit =
    Column(
        modifier
            .minduelElevation(7.dp, RoundedCornerShape(28.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MinduelGlyphIcon(glyph, null, Modifier.size(29.dp), MinduelPalette.Teal)
        Text(label, color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }

@Composable
public fun FriendsScreen(
    state: FriendsUiState,
    onBack: () -> Unit,
    onTabSelected: (FriendsTab) -> Unit,
    onFriendSelected: (String) -> Unit,
    onChallenge: (String) -> Unit,
    onRetry: () -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleFriends = remember(state.items, state.selectedTab) {
        state.items.filter {
            state.selectedTab != FriendsTab.AVAILABLE || it.availability == FriendAvailability.AVAILABLE
        }
    }
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(FRIENDS_SCREEN_TAG)) {
        MinduelTopBar(stringResource(R.string.friends_title), onBack, subtitle = stringResource(R.string.friends_subtitle))
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "tabs", contentType = "tabs") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FriendsTab.entries.forEach { tab ->
                        FilterChip(
                            tab == state.selectedTab,
                            { onTabSelected(tab) },
                            { Text(stringResource(tab.labelRes())) },
                            Modifier.weight(1f),
                        )
                    }
                }
            }
            if (state.loading || state.message != null) {
                item(key = "status", contentType = "status") {
                    MinduelLoadingOrMessage(
                        state.loading,
                        state.message,
                        isError = state.message != null,
                        onRetry = onRetry,
                        retryLabel = stringResource(R.string.profile_retry),
                    )
                }
            }
            if (!state.loading && state.items.isEmpty()) {
                item(key = "empty", contentType = "status") {
                    MinduelCard(Modifier.fillMaxWidth()) {
                        MinduelGlyphIcon(
                            MinduelGlyph.PEOPLE,
                            null,
                            Modifier.size(52.dp).align(Alignment.CenterHorizontally),
                            MinduelPalette.Teal,
                        )
                        Text(
                            stringResource(R.string.friends_backend_unavailable),
                            color = MinduelPalette.Ink,
                            modifier = Modifier.padding(top = 12.dp),
                            lineHeight = 21.sp,
                        )
                    }
                }
            } else {
                items(
                    items = visibleFriends,
                    key = { it.participantId },
                    contentType = { "friend" },
                ) { friend ->
                    FriendCard(friend, { onFriendSelected(friend.participantId) }, { onChallenge(friend.participantId) })
                }
            }
        }
        MinduelBottomNavigation(MinduelNavigationItem.COMMUNITY, onNavigation, navigationLabels())
    }
}

@Composable
private fun FriendCard(
    friend: FriendSummary,
    onOpen: () -> Unit,
    onChallenge: () -> Unit,
): Unit =
    MinduelCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatarImage(
                friend.avatarId,
                friend.alias,
                Modifier.size(86.dp).clip(CircleShape),
                contentScale = ContentScale.Crop,
            )
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(friend.alias, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                friend.title?.let { Text(it, color = MinduelPalette.PrimaryBlue, fontSize = 14.sp) }
                Text(
                    stringResource(friend.availability.labelRes()),
                    color =
                        if (friend.availability ==
                            FriendAvailability.AVAILABLE
                        ) {
                            MinduelPalette.Teal
                        } else {
                            MinduelPalette.Ink.copy(alpha = .6f)
                        },
                    fontSize = 13.sp,
                )
                Text(friend.languages.joinToString(" · "), color = MinduelPalette.Ink.copy(alpha = .6f), fontSize = 12.sp)
            }
            MinduelPrimaryButton(
                stringResource(R.string.friends_play),
                onChallenge,
                Modifier.fillMaxWidth(.28f),
                enabled =
                    friend.availability == FriendAvailability.AVAILABLE,
                glyph = MinduelGlyph.LIGHTNING,
            )
        }
        Text(
            stringResource(R.string.friends_view_profile),
            color = MinduelPalette.PrimaryBlue,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.End).clickable(role = Role.Button, onClick = onOpen).padding(12.dp),
        )
    }

@Composable
@Suppress("LongMethod") // Legacy profile presentation remains stateless while V1 exclusion is enforced by routing.
public fun FriendProfileScreen(
    state: FriendProfileUiState,
    onBack: () -> Unit,
    onMenuToggle: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
    onRemove: () -> Unit,
    onChallenge: () -> Unit,
    onChooseCompetition: () -> Unit,
    modifier: Modifier = Modifier,
): Unit =
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(FRIEND_PROFILE_SCREEN_TAG)) {
        MinduelTopBar(stringResource(R.string.friend_profile_title), onBack, trailing = {
            Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onMenuToggle), contentAlignment = Alignment.Center) {
                MinduelGlyphIcon(MinduelGlyph.MORE, stringResource(R.string.friend_more), Modifier.size(26.dp), MinduelPalette.Ink)
                DropdownMenu(state.menuExpanded, onDismissRequest = onMenuToggle) {
                    DropdownMenuItem(
                        { Text(stringResource(R.string.friend_report)) },
                        onReport,
                        leadingIcon = { MinduelGlyphIcon(MinduelGlyph.REPORT, null) },
                    )
                    DropdownMenuItem(
                        { Text(stringResource(R.string.friend_block)) },
                        onBlock,
                        leadingIcon = { MinduelGlyphIcon(MinduelGlyph.BLOCK, null) },
                    )
                    DropdownMenuItem({ Text(stringResource(R.string.friend_remove), color = Color(0xFFB3261E)) }, onRemove)
                }
            }
        })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val friend = state.friend
            if (friend == null) {
                MinduelCard(Modifier.fillMaxWidth()) {
                    Text(state.message ?: stringResource(R.string.friend_profile_unavailable), modifier = Modifier.padding(28.dp))
                }
            } else {
                MinduelCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProfileAvatarImage(
                            friend.avatarId,
                            friend.alias,
                            Modifier.size(130.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                        Column(Modifier.padding(start = 18.dp)) {
                            Text(friend.alias, fontWeight = FontWeight.Bold, fontSize = 27.sp)
                            friend.title?.let { Text(it, color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold) }
                            Text(stringResource(friend.availability.labelRes()), color = MinduelPalette.Teal)
                            Text(friend.languages.joinToString(" · "), color = MinduelPalette.Ink.copy(alpha = .65f))
                        }
                    }
                    state.bio?.let { Text(it, modifier = Modifier.padding(top = 14.dp)) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MinduelPrimaryButton(
                        stringResource(R.string.friend_challenge),
                        onChallenge,
                        Modifier.weight(1f),
                        enabled =
                            !state.submitting && friend.availability == FriendAvailability.AVAILABLE,
                        glyph = MinduelGlyph.LIGHTNING,
                    )
                    OutlinedButton(
                        onChooseCompetition,
                        Modifier.weight(1f).height(56.dp),
                        enabled = !state.submitting,
                        shape = RoundedCornerShape(22.dp),
                    ) {
                        Text(stringResource(R.string.friend_choose_competition), fontWeight = FontWeight.Bold)
                    }
                }
                MinduelCard(Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.friend_public_interests),
                        color = MinduelPalette.PrimaryBlue,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                    )
                    Text(
                        friend.interests.joinToString().ifBlank { stringResource(R.string.profile_not_set) },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                MinduelCard(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.friend_experience), color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold)
                    Text(
                        state.level?.let { stringResource(R.string.friend_level, it) }
                            ?: stringResource(R.string.profile_progression_unavailable),
                    )
                    state.experience?.let { Text(stringResource(R.string.profile_xp, it)) }
                    Text(
                        state.completedTogether?.let { stringResource(R.string.friend_completed_together, it) }
                            ?: stringResource(R.string.friend_shared_unavailable),
                        color = MinduelPalette.Ink.copy(alpha = .65f),
                    )
                }
            }
        }
    }

@Composable
private fun navigationLabels(): List<String> =
    listOf(
        stringResource(R.string.nav_discover),
        stringResource(R.string.nav_match),
        stringResource(R.string.nav_community),
        stringResource(R.string.nav_history),
        stringResource(R.string.nav_profile),
    )

private fun profileAvatar(avatarId: String): Int =
    when (avatarId.lowercase()) {
        "a02", "avatar-a02" -> R.drawable.profile_avatar_a02
        "a03", "avatar-a03" -> R.drawable.profile_avatar_a03
        "a04", "avatar-a04" -> R.drawable.profile_avatar_a04
        "a05", "avatar-a05" -> R.drawable.profile_avatar_a05
        "b01", "avatar-b01" -> R.drawable.profile_avatar_b01
        "b02", "avatar-b02" -> R.drawable.profile_avatar_b02
        else -> R.drawable.profile_avatar_a01
    }

private fun FriendsTab.labelRes(): Int =
    when (this) {
        FriendsTab.FRIENDS -> R.string.friends_tab_friends
        FriendsTab.AVAILABLE -> R.string.friends_tab_available
        FriendsTab.INVITATIONS -> R.string.friends_tab_invitations
    }

private fun FriendAvailability.labelRes(): Int =
    when (this) {
        FriendAvailability.AVAILABLE -> R.string.friends_available
        FriendAvailability.BUSY -> R.string.friends_busy
        FriendAvailability.UNAVAILABLE -> R.string.friends_unavailable
    }
