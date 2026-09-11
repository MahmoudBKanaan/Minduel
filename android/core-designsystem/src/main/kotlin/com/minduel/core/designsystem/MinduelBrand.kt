@file:Suppress("MatchingDeclarationName")

package com.minduel.core.designsystem

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

public object MinduelPalette {
    public val Background: Color = Color(0xFFF8F7FF)
    public val PrimaryBlue: Color = Color(0xFF2864C5)
    public val DeepBlue: Color = Color(0xFF1F56A9)
    public val Teal: Color = Color(0xFF087F82)
    public val Green: Color = Color(0xFF55AF8E)
    public val DarkGreen: Color = Color(0xFF17645F)
    public val Ink: Color = Color(0xFF1E1719)
    public val Card: Color = Color(0xFFFBFAFF)
    public val Yellow: Color = Color(0xFFFFC541)
    public val LinkOrange: Color = Color(0xFFB84B00)
}

@Composable
public fun MinduelLogo(
    size: Dp,
    modifier: Modifier = Modifier,
): Unit {
    Image(
        painter = painterResource(R.drawable.minduel_logo),
        contentDescription = stringResource(R.string.cd_minduel_logo),
        modifier = modifier.size(size),
    )
}

@Composable
public fun MinduelBrand(
    modifier: Modifier = Modifier,
    horizontal: Boolean = false,
    logoSize: Dp = 104.dp,
    wordmarkSize: TextUnit = 54.sp,
    taglineSize: TextUnit = 21.sp,
): Unit {
    if (horizontal) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            MinduelLogo(size = logoSize)
            Spacer(Modifier.width(12.dp))
            BrandWords(wordmarkSize = wordmarkSize, taglineSize = taglineSize)
        }
    } else {
        Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            MinduelLogo(size = logoSize)
            Spacer(Modifier.height(4.dp))
            BrandWords(wordmarkSize = wordmarkSize, taglineSize = taglineSize)
        }
    }
}

@Composable
private fun BrandWords(
    wordmarkSize: TextUnit,
    taglineSize: TextUnit,
): Unit {
    Text(
        text = stringResource(R.string.minduel_wordmark),
        style = TextStyle(
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF4B22D6), Color(0xFF2864C5), Color(0xFF01969B)),
            ),
            fontSize = wordmarkSize,
            lineHeight = wordmarkSize,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
        ),
    )
    Text(
        text = stringResource(R.string.minduel_tagline),
        color = MinduelPalette.Green,
        fontFamily = LocalMinduelFontFamily.current,
        fontSize = taglineSize,
        lineHeight = taglineSize,
    )
}
