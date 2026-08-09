package com.minduel.feature.startup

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
import androidx.compose.foundation.layout.width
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

@Composable
fun LoadingScreen(
    languageLabel: String,
    onLanguageClick: () -> Unit,
    onLearnMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
        StartupPromo(onLearnMore = onLearnMore)
        Spacer(Modifier.height(14.dp))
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
    Box(modifier = Modifier.fillMaxWidth().height(218.dp)) {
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
        MinduelBrand(
            modifier = Modifier.align(Alignment.Center),
            logoSize = 126.dp,
            wordmarkSize = 48.sp,
            taglineSize = 19.sp,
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
        repeat(3) {
            Image(
                painter = painterResource(R.drawable.startup_loading_icon),
                contentDescription = null,
                modifier = Modifier.size(38.dp).shadow(4.dp, CircleShape),
            )
        }
    }
}

@Composable
private fun PreparingCard() {
    Box(
        modifier = Modifier
            .padding(horizontal = 50.dp, vertical = 15.dp)
            .fillMaxWidth()
            .height(180.dp)
            .shadow(8.dp, RoundedCornerShape(28.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(28.dp)),
    ) {
        Image(
            painter = painterResource(R.drawable.startup_cloud),
            contentDescription = null,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp).height(88.dp),
        )
        Text(
            text = stringResource(R.string.startup_preparing_message),
            color = MinduelPalette.DarkGreen,
            textAlign = TextAlign.Center,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 23.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp),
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
            .shadow(7.dp, RoundedCornerShape(24.dp))
            .background(Color(0xFFFAFCF8), RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onLearnMore)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MinduelLogo(size = 56.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.startup_promo),
            color = MinduelPalette.DeepBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 17.sp,
            modifier = Modifier.width(174.dp),
        )
        Text(
            text = stringResource(R.string.startup_learn_more),
            color = MinduelPalette.DeepBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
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
    Row(
        modifier = modifier
            .height(48.dp)
            .shadow(7.dp, RoundedCornerShape(16.dp))
            .background(MinduelPalette.Card, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(LOADING_LANGUAGE_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = stringResource(R.string.startup_globe), color = MinduelPalette.Green, fontSize = 25.sp)
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = Color(0xFF4D2BD3),
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
        Spacer(Modifier.width(6.dp))
        Text(text = stringResource(R.string.startup_dropdown), color = MinduelPalette.Teal, fontSize = 20.sp)
    }
}
