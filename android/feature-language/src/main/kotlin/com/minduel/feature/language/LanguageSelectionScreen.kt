package com.minduel.feature.language

import androidx.compose.foundation.Image
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelArabicFontFamily
import com.minduel.core.designsystem.MinduelCenteredArrow
import com.minduel.core.designsystem.MinduelEnglishFontFamily
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelPalette
import com.minduel.core.model.ContentLanguage

const val LANGUAGE_SCREEN_TAG = "language-screen"
const val ARABIC_LANGUAGE_TAG = "language-arabic"
const val ENGLISH_LANGUAGE_TAG = "language-english"
const val LANGUAGE_CONTINUE_TAG = "language-continue"

@Composable
fun LanguageSelectionScreen(
    selectedLanguage: ContentLanguage,
    onLanguageSelected: (ContentLanguage) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MinduelPalette.Background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .testTag(LANGUAGE_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.language_minduel_horizontal_logo),
            contentDescription = stringResource(R.string.cd_minduel_horizontal_logo),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .padding(top = 28.dp)
                .fillMaxWidth(0.968f)
                .aspectRatio(5412f / 2049f),
        )
        Spacer(Modifier.height(24.dp))
        LanguageWelcome()
        Spacer(Modifier.height(24.dp))
        LanguageSelectorPanel(selectedLanguage, onLanguageSelected, onContinue)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LanguageWelcome() {
    Text(
        text = stringResource(R.string.language_welcome_english),
        color = MinduelPalette.PrimaryBlue,
        fontFamily = MinduelEnglishFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        textAlign = TextAlign.Center,
    )
    Text(
        text = stringResource(R.string.language_welcome_arabic),
        color = MinduelPalette.PrimaryBlue,
        fontFamily = MinduelArabicFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 29.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun LanguageSelectorPanel(
    selectedLanguage: ContentLanguage,
    onLanguageSelected: (ContentLanguage) -> Unit,
    onContinue: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().minduelElevation(8.dp, RoundedCornerShape(42.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(42.dp))
            .padding(horizontal = 14.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        LanguageCard(
            language = ContentLanguage.ARABIC,
            selected = selectedLanguage == ContentLanguage.ARABIC,
            onClick = { onLanguageSelected(ContentLanguage.ARABIC) },
            modifier = Modifier.testTag(ARABIC_LANGUAGE_TAG),
        )
        LanguageCard(
            language = ContentLanguage.ENGLISH,
            selected = selectedLanguage == ContentLanguage.ENGLISH,
            onClick = { onLanguageSelected(ContentLanguage.ENGLISH) },
            modifier = Modifier.testTag(ENGLISH_LANGUAGE_TAG),
        )
        LanguageContinueButton(selectedLanguage, onContinue)
        LanguageChangeLater(selectedLanguage, Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun LanguageContinueButton(selectedLanguage: ContentLanguage, onContinue: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).minduelElevation(7.dp, RoundedCornerShape(30.dp))
            .background(MinduelPalette.PrimaryBlue, RoundedCornerShape(30.dp))
            .clickable(role = Role.Button, onClick = onContinue).padding(horizontal = 18.dp)
            .testTag(LANGUAGE_CONTINUE_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (selectedLanguage == ContentLanguage.ARABIC) ContinueArrow(pointsLeft = true) else Spacer(Modifier.size(48.dp))
        Text(
            text = if (selectedLanguage == ContentLanguage.ARABIC) stringResource(R.string.language_continue_arabic) else stringResource(R.string.language_continue_english),
            color = Color.White,
            fontFamily = if (selectedLanguage == ContentLanguage.ARABIC) {
                MinduelArabicFontFamily
            } else {
                MinduelEnglishFontFamily
            },
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
        )
        if (selectedLanguage == ContentLanguage.ENGLISH) ContinueArrow(pointsLeft = false) else Spacer(Modifier.size(48.dp))
    }
}

@Composable
private fun LanguageChangeLater(selectedLanguage: ContentLanguage, modifier: Modifier) {
    Row(
        modifier = modifier.minduelElevation(7.dp, RoundedCornerShape(28.dp))
            .fillMaxWidth()
            .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
            .padding(horizontal = 15.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.language_globe), null, Modifier.size(30.dp))
        Spacer(Modifier.width(9.dp))
        Text(
            text = if (selectedLanguage == ContentLanguage.ARABIC) stringResource(R.string.language_change_later_arabic) else stringResource(R.string.language_change_later_english),
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .then(
                    if (selectedLanguage == ContentLanguage.ENGLISH) {
                        Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            repeatDelayMillis = 0,
                            initialDelayMillis = 750,
                            spacing = MarqueeSpacing.fractionOfContainer(0.25f),
                        )
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

@Composable
private fun LanguageCard(
    language: ContentLanguage,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val isArabic = language == ContentLanguage.ARABIC
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .minduelElevation(8.dp, RoundedCornerShape(34.dp))
            .background(Color.White, RoundedCornerShape(34.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(18.dp),
    ) {
        SelectionMark(selected = selected, modifier = Modifier.align(if (isArabic) Alignment.TopStart else Alignment.TopEnd))
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            if (isArabic) {
                LanguageIcon(language = language)
                LanguageName(language = language)
                LanguagePreview(language = language)
            } else {
                LanguagePreview(language = language)
                LanguageName(language = language)
                LanguageIcon(language = language)
            }
        }
    }
}

@Composable
private fun LanguageIcon(language: ContentLanguage) {
    Image(
        painter = painterResource(
            if (language == ContentLanguage.ARABIC) R.drawable.language_arabic_icon else R.drawable.language_english_icon,
        ),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(74.dp),
    )
}

@Composable
private fun LanguagePreview(language: ContentLanguage) {
    Image(
        painter = painterResource(
            if (language == ContentLanguage.ARABIC) R.drawable.language_arabic_preview else R.drawable.language_english_preview,
        ),
        contentDescription = if (language == ContentLanguage.ARABIC) {
            stringResource(R.string.cd_arabic_preview)
        } else {
            stringResource(R.string.cd_english_preview)
        },
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(86.dp),
    )
}

@Composable
private fun LanguageName(language: ContentLanguage) {
    Text(
        text = if (language == ContentLanguage.ARABIC) {
            stringResource(R.string.language_arabic_native)
        } else {
            stringResource(R.string.language_english_native)
        },
        color = MinduelPalette.PrimaryBlue,
        fontFamily = if (language == ContentLanguage.ARABIC) {
            MinduelArabicFontFamily
        } else {
            MinduelEnglishFontFamily
        },
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SelectionMark(selected: Boolean, modifier: Modifier) {
    Box(
        modifier = modifier
            .size(30.dp)
            .background(if (selected) MinduelPalette.PrimaryBlue else Color.White.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = stringResource(R.string.language_check), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ContinueArrow(pointsLeft: Boolean) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .minduelElevation(4.dp, CircleShape)
            .background(MinduelPalette.Card, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        MinduelCenteredArrow(pointsLeft = pointsLeft, modifier = Modifier.size(24.dp))
    }
}
