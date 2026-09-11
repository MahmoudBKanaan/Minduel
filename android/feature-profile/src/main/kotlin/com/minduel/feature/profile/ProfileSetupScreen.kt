package com.minduel.feature.profile

import android.graphics.BitmapFactory
import androidx.annotation.StringRes
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelForwardArrow
import com.minduel.core.designsystem.MinduelOnboardingProgress
import com.minduel.core.designsystem.MinduelPalette

public const val PROFILE_SETUP_SCREEN_TAG: String = "profile-setup-screen"

public enum class ProfileAliasAvailability { NOT_CHECKED, CHECKING, AVAILABLE, UNAVAILABLE, CHECK_FAILED }

public data class ProfileSetupUiState(
    val alias: String = "",
    val aliasAvailability: ProfileAliasAvailability = ProfileAliasAvailability.NOT_CHECKED,
    val selectedAvatarId: String? = null,
    val customAvatarBytes: ByteArray? = null,
    val cataloguePage: Int = 0,
    val busy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

public data class CuratedAvatar(
    val id: String,
    @DrawableRes val drawable: Int,
    val catalogueNumber: Int,
    val isPhotoPicker: Boolean = false,
)

public val MinduelCuratedAvatars: List<CuratedAvatar> =
    listOf(
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000001", R.drawable.profile_avatar_a01, 1),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000002", R.drawable.profile_avatar_a02, 2),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000003", R.drawable.profile_avatar_a03, 3),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000004", R.drawable.profile_avatar_a04, 4),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000005", R.drawable.profile_avatar_a05, 5),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000006", R.drawable.profile_avatar_a06, 6),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000007", R.drawable.profile_avatar_a07, 7),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000008", R.drawable.profile_avatar_a08, 8),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-110000000009", R.drawable.profile_avatar_a09, 9, isPhotoPicker = true),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000001", R.drawable.profile_avatar_b01, 10),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000002", R.drawable.profile_avatar_b02, 11),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000003", R.drawable.profile_avatar_b03, 12),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000004", R.drawable.profile_avatar_b04, 13),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000005", R.drawable.profile_avatar_b05, 14),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000006", R.drawable.profile_avatar_b06, 15),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000007", R.drawable.profile_avatar_b07, 16),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000008", R.drawable.profile_avatar_b08, 17),
        CuratedAvatar("8d69e3c8-7b51-4b33-9a0b-220000000009", R.drawable.profile_avatar_a09, 18, isPhotoPicker = true),
    )

public fun isProfileAliasValid(alias: String): Boolean = com.minduel.core.model.LocalizedTextPolicy.isAliasValid(alias)

@Composable
public fun ProfileSetupScreen(
    state: ProfileSetupUiState,
    onAliasChange: (String) -> Unit,
    onAvatarSelected: (String) -> Unit,
    onCataloguePageChange: (Int) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    showOnboardingProgress: Boolean = true,
    onChoosePhoto: () -> Unit = {},
) {
    val aliasValid = isProfileAliasValid(state.alias)
    val avatars = MinduelCuratedAvatars.drop(state.cataloguePage.coerceIn(0, 1) * 9).take(9)
    val catalogueDescription = stringResource(R.string.profile_catalogue_page, state.cataloguePage + 1)
    val stepOneDescription = stringResource(R.string.profile_step_one_current)
    val stepTwoDescription = stringResource(R.string.profile_step_two_next)
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MinduelPalette.Background)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .testTag(PROFILE_SETUP_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProfileSetupHeader(
            stepOneDescription = stepOneDescription,
            stepTwoDescription = stepTwoDescription,
            showOnboardingProgress = showOnboardingProgress,
            onBack = onBack,
        )
        ProfileSetupHero()
        ProfileSetupCard(
            state = state,
            avatars = avatars,
            aliasValid = aliasValid,
            cataloguePage = state.cataloguePage,
            catalogueDescription = catalogueDescription,
            onAliasChange = onAliasChange,
            onAvatarSelected = onAvatarSelected,
            onChoosePhoto = onChoosePhoto,
            onCataloguePageChange = onCataloguePageChange,
        )
        ProfileContinueButton(busy = state.busy, onContinue = onContinue)
    }
}

@Composable
private fun ProfileSetupHeader(
    stepOneDescription: String,
    stepTwoDescription: String,
    showOnboardingProgress: Boolean,
    onBack: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Image(
            painterResource(R.drawable.profile_back),
            stringResource(R.string.profile_back),
            Modifier.size(54.dp).clickable(role = Role.Button, onClick = onBack),
        )
        if (showOnboardingProgress) {
            MinduelOnboardingProgress(
                currentStep = 1,
                stepOneDescription = stepOneDescription,
                stepTwoDescription = stepTwoDescription,
            )
        } else {
            Spacer(Modifier.size(width = 92.dp, height = 38.dp))
        }
        Spacer(Modifier.size(54.dp))
    }
}

@Composable
private fun ProfileSetupHero(): Unit =
    Row(
        Modifier.fillMaxWidth().height(174.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Image(
            painterResource(R.drawable.profile_microphone),
            stringResource(R.string.cd_profile_microphone),
            contentScale = ContentScale.Fit,
            modifier = Modifier.weight(1f).height(168.dp),
        )
        Image(
            painterResource(R.drawable.profile_logo_english_squared),
            stringResource(R.string.profile_logo_description),
            contentScale = ContentScale.Fit,
            modifier = Modifier.weight(1f).height(168.dp),
        )
    }

@Composable
private fun ProfileSetupCard(
    state: ProfileSetupUiState,
    avatars: List<CuratedAvatar>,
    aliasValid: Boolean,
    cataloguePage: Int,
    catalogueDescription: String,
    onAliasChange: (String) -> Unit,
    onAvatarSelected: (String) -> Unit,
    onChoosePhoto: () -> Unit,
    onCataloguePageChange: (Int) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .minduelElevation(8.dp, RoundedCornerShape(34.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(34.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProfileAliasEditor(
            alias = state.alias,
            aliasValid = aliasValid,
            availability = state.aliasAvailability,
            onAliasChange = onAliasChange,
        )
        ProfileAvatarSelector(
            avatars = avatars,
            selectedAvatarId = state.selectedAvatarId,
            customAvatarBytes = state.customAvatarBytes,
            cataloguePage = cataloguePage,
            catalogueDescription = catalogueDescription,
            busy = state.busy,
            onAvatarSelected = onAvatarSelected,
            onChoosePhoto = onChoosePhoto,
            onCataloguePageChange = onCataloguePageChange,
        )
        if (state.message != null) {
            Text(
                state.message,
                color = if (state.isError) Color(0xFFB3261E) else Color(0xFF08775C),
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun ProfileAliasEditor(
    alias: String,
    aliasValid: Boolean,
    availability: ProfileAliasAvailability,
    onAliasChange: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .minduelElevation(6.dp, RoundedCornerShape(30.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(30.dp))
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = alias,
            onValueChange = onAliasChange,
            singleLine = true,
            textStyle =
                TextStyle(
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    textAlign = TextAlign.Center,
                ),
            cursorBrush = SolidColor(MinduelPalette.PrimaryBlue),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (alias.isEmpty()) {
                        Text(
                            stringResource(R.string.profile_alias_hint),
                            color = MinduelPalette.PrimaryBlue,
                            fontFamily = LocalMinduelFontFamily.current,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                        )
                    }
                    inner()
                }
            },
        )
    }
    val feedbackResource = profileAliasFeedbackResource(aliasValid, availability)
    val feedbackIsError = aliasValid && availability in setOf(ProfileAliasAvailability.UNAVAILABLE, ProfileAliasAvailability.CHECK_FAILED)
    Text(
        text = stringResource(feedbackResource),
        color =
            when {
                feedbackIsError -> Color(0xFFB3261E)
                aliasValid && availability == ProfileAliasAvailability.AVAILABLE -> Color(0xFF009C9A)
                else -> MinduelPalette.PrimaryBlue
            },
        fontFamily = LocalMinduelFontFamily.current,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .testTag("profile-alias-feedback")
                .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@StringRes
internal fun profileAliasFeedbackResource(
    aliasValid: Boolean,
    availability: ProfileAliasAvailability,
): Int =
    when {
        !aliasValid -> R.string.profile_alias_help
        availability == ProfileAliasAvailability.AVAILABLE -> R.string.profile_alias_available
        availability == ProfileAliasAvailability.UNAVAILABLE -> R.string.profile_alias_unavailable
        availability == ProfileAliasAvailability.CHECK_FAILED -> R.string.profile_alias_check_failed
        else -> R.string.profile_alias_checking
    }

@Composable
private fun ProfileAvatarSelector(
    avatars: List<CuratedAvatar>,
    selectedAvatarId: String?,
    customAvatarBytes: ByteArray?,
    cataloguePage: Int,
    catalogueDescription: String,
    busy: Boolean,
    onAvatarSelected: (String) -> Unit,
    onChoosePhoto: () -> Unit,
    onCataloguePageChange: (Int) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
            .padding(14.dp),
    ) {
        Text(
            stringResource(R.string.profile_choose_avatar),
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
        )
        Spacer(Modifier.height(10.dp))
        avatars.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { avatar ->
                    AvatarTile(
                        avatar = avatar,
                        selected = if (avatar.isPhotoPicker) customAvatarBytes != null || selectedAvatarId != null && MinduelCuratedAvatars.none { it.id == selectedAvatarId } else selectedAvatarId == avatar.id,
                        customAvatarBytes = if (avatar.isPhotoPicker) customAvatarBytes else null,
                        customAvatarId = if (avatar.isPhotoPicker && selectedAvatarId != null && MinduelCuratedAvatars.none { it.id == selectedAvatarId }) selectedAvatarId else null,
                        enabled = !busy,
                        onClick = { if (avatar.isPhotoPicker) onChoosePhoto() else onAvatarSelected(avatar.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        AvatarCatalogueNavigation(
            page = cataloguePage,
            pageDescription = catalogueDescription,
            enabled = !busy,
            onPageChange = onCataloguePageChange,
        )
    }
}

@Composable
private fun AvatarCatalogueNavigation(
    page: Int,
    pageDescription: String,
    enabled: Boolean,
    onPageChange: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        AvatarCatalogueButton(
            text = "‹",
            description = stringResource(R.string.profile_previous_avatars),
            enabled = enabled && page > 0,
            onClick = { onPageChange(page - 1) },
        )
        Text(
            pageDescription,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
        )
        AvatarCatalogueButton(
            text = "›",
            description = stringResource(R.string.profile_next_avatars),
            enabled = enabled && page < 1,
            onClick = { onPageChange(page + 1) },
        )
    }
}

@Composable
private fun AvatarCatalogueButton(
    text: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(42.dp)
            .background(if (enabled) MinduelPalette.PrimaryBlue else Color(0xFFCBD5E5), CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 28.sp)
    }
}

@Composable
private fun ProfileContinueButton(
    busy: Boolean,
    onContinue: () -> Unit,
): Unit =
    Row(
        Modifier
            .padding(top = 14.dp, bottom = 16.dp)
            .fillMaxWidth()
            .height(64.dp)
            .minduelElevation(7.dp, RoundedCornerShape(32.dp))
            .background(if (busy) Color(0xFF94ACD2) else MinduelPalette.PrimaryBlue, RoundedCornerShape(32.dp))
            .clickable(enabled = !busy, role = Role.Button, onClick = onContinue)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(Modifier.size(48.dp))
        Text(
            stringResource(R.string.profile_continue),
            color = Color.White,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
        )
        Box(
            Modifier.size(48.dp).minduelElevation(4.dp, CircleShape).background(MinduelPalette.Card, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            MinduelForwardArrow(Modifier.size(24.dp))
        }
    }

@Composable
private fun AvatarTile(
    avatar: CuratedAvatar,
    selected: Boolean,
    customAvatarBytes: ByteArray?,
    customAvatarId: String?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val description = if (avatar.isPhotoPicker) stringResource(R.string.profile_choose_photo) else stringResource(R.string.profile_avatar_description, avatar.catalogueNumber)
    val preview = remember(customAvatarBytes) { customAvatarBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    val tileShape = RoundedCornerShape(30.dp)
    Box(
        modifier
            .aspectRatioSafe()
            .minduelElevation(5.dp, tileShape)
            .background(Color(0xFFD6EEEA), tileShape)
            .clickable(enabled = enabled, role = if (avatar.isPhotoPicker) Role.Button else Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = description
                this.selected = selected
            },
    ) {
        if (preview != null) Image(preview, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else if (customAvatarId != null) ProfileAvatarImage(customAvatarId, null, Modifier.fillMaxSize())
        else Image(painterResource(avatar.drawable), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (selected) Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(24.dp)
                .minduelElevation(2.dp, CircleShape)
                .background(if (selected) MinduelPalette.PrimaryBlue else Color(0xEEFFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("✓", color = if (selected) Color.White else Color.Transparent, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
    }
}

private fun Modifier.aspectRatioSafe(): Modifier = this.height(92.dp)
