package com.minduel.feature.startup

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.minduel.core.designsystem.LocalMinduelFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelBrand
import com.minduel.core.designsystem.MinduelLogo
import com.minduel.core.designsystem.MinduelPalette

const val LOADING_SCREEN_TAG = "loading-screen"
const val LOADING_LANGUAGE_TAG = "loading-language"
const val LOADING_LEARN_MORE_TAG = "loading-learn-more"
const val LOADING_LEARN_MORE_DIALOG_TAG = "loading-learn-more-dialog"

@Composable
fun LoadingScreen(
    languageLabel: String,
    onLanguageClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var learnMoreVisible by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MinduelPalette.Background)
            .verticalScroll(rememberScrollState())
            .testTag(LOADING_SCREEN_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoadingHeader(languageLabel = languageLabel, onLanguageClick = onLanguageClick)

        Image(
            painter = painterResource(R.drawable.startup_hero),
            contentDescription = stringResource(R.string.cd_people_having_conversation),
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().height(198.dp),
        )

        LoadingStatus()
        PreparingCard()
        StartupPromo(onLearnMore = { learnMoreVisible = true })
        Spacer(Modifier.height(14.dp))
    }
    if (learnMoreVisible) {
        AlertDialog(
            onDismissRequest = { learnMoreVisible = false },
            title = { Text(stringResource(R.string.startup_learn_more_title)) },
            text = { Text(stringResource(R.string.startup_learn_more_body)) },
            confirmButton = {
                TextButton(onClick = { learnMoreVisible = false }) {
                    Text(stringResource(R.string.startup_learn_more_close))
                }
            },
            modifier = Modifier.testTag(LOADING_LEARN_MORE_DIALOG_TAG),
        )
    }
}

@Composable
fun StartupBlockedScreen(
    updateRequired: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().background(MinduelPalette.Background).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MinduelBrand(logoSize = 112.dp, wordmarkSize = 42.sp, taglineSize = 18.sp)
        Spacer(Modifier.height(32.dp))
        Text(
            text = stringResource(if (updateRequired) R.string.startup_update_title else R.string.startup_maintenance_title),
            color = MinduelPalette.DeepBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(if (updateRequired) R.string.startup_update_body else R.string.startup_maintenance_body),
            color = MinduelPalette.DarkGreen,
            fontFamily = LocalMinduelFontFamily.current,
            fontSize = 17.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LoadingHeader(
    languageLabel: String,
    onLanguageClick: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxWidth().height(230.dp)) {
        Image(
            painter = painterResource(R.drawable.startup_circles),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 38.dp).size(34.dp),
        )
        Image(
            painter = painterResource(R.drawable.startup_circles),
            contentDescription = null,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 38.dp).size(34.dp),
        )
        Image(
            painter = painterResource(R.drawable.startup_minduel_brand),
            contentDescription = stringResource(R.string.cd_minduel_brand),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 14.dp)
                .height(184.dp),
        )
        LanguagePill(
            label = languageLabel,
            onClick = onLanguageClick,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 18.dp),
        )
    }
}

@Composable
private fun LoadingStatus() {
    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.startup_loading),
        color = MinduelPalette.Teal,
        fontFamily = LocalMinduelFontFamily.current,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
    )
    Row(
        modifier = Modifier.padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(3) { index ->
            Image(
                painter = painterResource(R.drawable.startup_loading_icon),
                contentDescription = null,
                modifier = Modifier
                    .size(38.dp)
                    .rotate(index * 120f)
                    .minduelElevation(4.dp, CircleShape),
            )
        }
    }
}

@Composable
private fun PreparingCard() {
    Column(
        modifier = Modifier
            .padding(horizontal = 50.dp, vertical = 15.dp)
            .fillMaxWidth()
            .height(180.dp)
            .minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.startup_cloud),
            contentDescription = null,
            modifier = Modifier.height(86.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.startup_preparing_message),
            color = MinduelPalette.DarkGreen,
            textAlign = TextAlign.Center,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            lineHeight = 20.sp,
        )
    }
}

@Composable
private fun StartupPromo(onLearnMore: () -> Unit) {
    Row(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(72.dp)
            .minduelElevation(8.dp, RoundedCornerShape(32.dp))
            .background(Color(0xFFFAFCF8), RoundedCornerShape(32.dp))
            .clickable(role = Role.Button, onClick = onLearnMore)
            .testTag(LOADING_LEARN_MORE_TAG)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MinduelLogo(size = 56.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.startup_promo),
            color = MinduelPalette.DeepBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            modifier = Modifier.width(188.dp),
        )
        Text(
            text = stringResource(R.string.startup_learn_more),
            color = MinduelPalette.DeepBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
        )
        Text(
            text = stringResource(R.string.startup_chevron),
            color = MinduelPalette.Green,
            fontSize = 24.sp,
        )
    }
}

@Composable
private fun LanguagePill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(LOADING_LANGUAGE_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(38.dp)
                .minduelElevation(7.dp, RoundedCornerShape(14.dp))
                .background(MinduelPalette.Card, RoundedCornerShape(14.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StartupGlobe(Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                color = Color(0xFF4D2BD3),
                fontFamily = LocalMinduelFontFamily.current,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
            )
            Spacer(Modifier.width(3.dp))
            StartupDropdown(Modifier.size(width = 12.dp, height = 9.dp))
        }
    }
}

@Composable
private fun StartupGlobe(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        drawCircle(MinduelPalette.Green, style = Stroke(stroke, cap = StrokeCap.Round))
        drawOval(
            color = MinduelPalette.Green,
            topLeft = Offset(size.width * 0.27f, 0f),
            size = Size(size.width * 0.46f, size.height),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        drawLine(MinduelPalette.Green, Offset(0f, size.height * 0.36f), Offset(size.width, size.height * 0.36f), stroke, StrokeCap.Round)
        drawLine(MinduelPalette.Green, Offset(0f, size.height * 0.64f), Offset(size.width, size.height * 0.64f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun StartupDropdown(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 2.5.dp.toPx()
        drawLine(MinduelPalette.Teal, Offset(size.width * 0.12f, size.height * 0.18f), Offset(size.width * 0.5f, size.height * 0.82f), stroke, StrokeCap.Round)
        drawLine(MinduelPalette.Teal, Offset(size.width * 0.5f, size.height * 0.82f), Offset(size.width * 0.88f, size.height * 0.18f), stroke, StrokeCap.Round)
    }
}
