@file:Suppress("FunctionName") // Compose entry points intentionally use PascalCase.

package com.minduel.feature.consent

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelForwardArrow
import com.minduel.core.designsystem.MinduelPalette

public const val CONSENT_SCREEN_TAG: String = "consent-screen"
private const val CONSENT_HERO_ASPECT_RATIO: Float = 5292f / 3519f

public enum class ConsentChoice { ADULT, TERMS, PRIVACY_COMMUNITY, PROFILING, MATCHING, ANALYTICS }

public data class ConsentSelection(
    val adult: Boolean = false,
    val terms: Boolean = false,
    val privacyCommunity: Boolean = false,
    val profiling: Boolean = false,
    val matching: Boolean = false,
    val analytics: Boolean = false,
) {
    public val mandatoryAccepted: Boolean get() = adult && terms && privacyCommunity
    public val allSelected: Boolean get() = mandatoryAccepted && profiling && matching && analytics
}

@Composable
@Suppress("LongMethod") // The screen is a linear Compose layout; state and actions remain caller-owned.
public fun ConsentScreen(
    selection: ConsentSelection,
    policiesLoading: Boolean,
    microphoneGranted: Boolean,
    submitting: Boolean,
    errorMessage: String?,
    onToggle: (ConsentChoice) -> Unit,
    onSelectAll: () -> Unit,
    onMicrophoneRequest: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .background(MinduelPalette.Background)
                .verticalScroll(rememberScrollState())
                .testTag(CONSENT_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.consent_hero),
            contentDescription = stringResource(R.string.cd_consent_hero),
            contentScale = ContentScale.Fit,
            modifier =
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .aspectRatio(CONSENT_HERO_ASPECT_RATIO),
        )
        ConsentOptions(selection, policiesLoading, onToggle, onSelectAll)
        Row(
            modifier =
                Modifier
                    .padding(horizontal = 24.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .height(64.dp)
                    .shadow(7.dp, RoundedCornerShape(28.dp))
                    .background(MinduelPalette.Green, RoundedCornerShape(28.dp))
                    .clickable(role = Role.Button, onClick = onMicrophoneRequest)
                    .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(46.dp).background(Color(0xFFDDF7F3), CircleShape), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.consent_microphone), stringResource(R.string.cd_microphone), Modifier.size(32.dp))
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text(
                    if (microphoneGranted) {
                        stringResource(
                            R.string.consent_microphone_granted,
                        )
                    } else {
                        stringResource(R.string.consent_microphone_title)
                    },
                    color = Color.White,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                )
                Text(
                    stringResource(R.string.consent_microphone_body),
                    color = Color.White,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                )
            }
        }
        if (errorMessage !=
            null
        ) {
            Text(errorMessage, color = Color(0xFFB3261E), modifier = Modifier.padding(horizontal = 30.dp, vertical = 4.dp))
        }
        Row(
            modifier =
                Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .fillMaxWidth()
                    .height(68.dp)
                    .shadow(7.dp, RoundedCornerShape(32.dp))
                    .background(
                        if (selection.mandatoryAccepted &&
                            !submitting
                        ) {
                            MinduelPalette.PrimaryBlue
                        } else {
                            Color(0xFF94ACD2)
                        },
                        RoundedCornerShape(32.dp),
                    ).clickable(enabled = selection.mandatoryAccepted && !submitting, role = Role.Button, onClick = onContinue)
                    .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.size(48.dp))
            Text(
                stringResource(R.string.consent_continue),
                color = Color.White,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
            )
            Box(Modifier.size(48.dp).background(MinduelPalette.Card, CircleShape), contentAlignment = Alignment.Center) {
                MinduelForwardArrow(Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun ConsentOptions(
    selection: ConsentSelection,
    policiesLoading: Boolean,
    onToggle: (ConsentChoice) -> Unit,
    onSelectAll: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(36.dp))
                .background(MinduelPalette.Card, RoundedCornerShape(36.dp))
                .padding(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ConsentCard(stringResource(R.string.consent_select_all), null, selection.allSelected, onSelectAll, 72)
        ConsentCard(stringResource(R.string.consent_adult_title), stringResource(R.string.consent_adult_body), selection.adult, {
            onToggle(ConsentChoice.ADULT)
        }, 88)
        ConsentCard(stringResource(R.string.consent_terms_title), stringResource(R.string.consent_terms_body), selection.terms, {
            onToggle(ConsentChoice.TERMS)
        }, 80)
        ConsentCard(
            stringResource(
                R.string.consent_privacy_title,
            ),
            stringResource(R.string.consent_privacy_body),
            selection.privacyCommunity,
            {
                onToggle(ConsentChoice.PRIVACY_COMMUNITY)
            },
            88,
        )
        ConsentCard(
            stringResource(
                R.string.consent_profiling_title,
            ),
            stringResource(R.string.consent_profiling_body),
            selection.profiling,
            {
                onToggle(ConsentChoice.PROFILING)
            },
            88,
        )
        ConsentCard(stringResource(R.string.consent_matching_title), stringResource(R.string.consent_matching_body), selection.matching, {
            onToggle(ConsentChoice.MATCHING)
        }, 88)
        ConsentCard(
            stringResource(
                R.string.consent_analytics_title,
            ),
            stringResource(R.string.consent_analytics_body),
            selection.analytics,
            {
                onToggle(ConsentChoice.ANALYTICS)
            },
            88,
        )
        if (policiesLoading) Text(stringResource(R.string.consent_loading_policies), color = MinduelPalette.DeepBlue, fontSize = 13.sp)
    }
}

@Composable
private fun ConsentCard(
    title: String,
    body: String?,
    checked: Boolean,
    onClick: () -> Unit,
    minHeight: Int,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight.dp)
                .shadow(6.dp, RoundedCornerShape(28.dp))
                .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
                .clickable(role = Role.Checkbox, onClick = onClick)
                .semantics { selected = checked }
                .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = MinduelPalette.PrimaryBlue,
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize =
                    if (body ==
                        null
                    ) {
                        21.6.sp
                    } else {
                        16.8.sp
                    },
                lineHeight = if (body == null) 23.8.sp else 18.5.sp,
            )
            if (body !=
                null
            ) {
                Text(
                    body,
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    lineHeight = 15.sp,
                )
            }
        }
        Box(
            Modifier
                .size(
                    34.dp,
                ).shadow(4.dp, CircleShape)
                .background(if (checked) MinduelPalette.PrimaryBlue else MinduelPalette.Card, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Text(stringResource(R.string.consent_check), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        }
    }
}
