package com.minduel.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** App-level accessibility setting. State changes must remain immediate when motion is reduced. */
public val LocalMinduelReducedMotion: androidx.compose.runtime.ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { false }

public enum class MinduelGlyph {
    BACK, SHARE, HOME, COMPASS, SEARCH, SHUFFLE, COMMUNITY, PEOPLE, HISTORY, PROFILE, SETTINGS, PRIVACY,
    MICROPHONE, NETWORK, CHECK, INFO, TROPHY, LIGHTNING, MORE, REPORT, BLOCK, DELETE,
    DOWNLOAD, LANGUAGE, NOTIFICATIONS, ACCESSIBILITY, AUDIO, SECURITY, HELP, ACCOUNT,
    EDIT, LOCATION, EDUCATION, REFRESH, CLOSE, SEND, BOOKMARK, SUPPORT, CHEVRON,
}

@Composable
@Suppress("CyclomaticComplexMethod") // Exhaustive renderer: each enum branch draws one distinct glyph.
public fun MinduelGlyphIcon(
    glyph: MinduelGlyph,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = MinduelPalette.PrimaryBlue,
): Unit {
    val mirror = LocalLayoutDirection.current == LayoutDirection.Rtl && glyph in setOf(MinduelGlyph.BACK, MinduelGlyph.CHEVRON)
    Canvas(
    modifier = modifier
        .size(24.dp)
        .then(if (mirror) Modifier.graphicsLayer { scaleX = -1f } else Modifier)
        .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier),
) {
    val w = size.width
    val h = size.height
    val stroke = size.minDimension * 0.095f
    fun line(a: Offset, b: Offset, color: Color = tint) = drawLine(color, a, b, stroke, StrokeCap.Round)
    fun circle(center: Offset, radius: Float, color: Color = tint, filled: Boolean = false) =
        if (filled) drawCircle(color, radius, center) else drawCircle(color, radius, center, style = Stroke(stroke))
    when (glyph) {
        MinduelGlyph.BACK -> { line(Offset(w * .72f, h * .16f), Offset(w * .30f, h * .5f)); line(Offset(w * .30f, h * .5f), Offset(w * .72f, h * .84f)) }
        MinduelGlyph.CHEVRON -> { line(Offset(w * .35f, h * .20f), Offset(w * .65f, h * .5f)); line(Offset(w * .65f, h * .5f), Offset(w * .35f, h * .80f)) }
        MinduelGlyph.CLOSE -> { line(Offset(w * .22f, h * .22f), Offset(w * .78f, h * .78f)); line(Offset(w * .78f, h * .22f), Offset(w * .22f, h * .78f)) }
        MinduelGlyph.MORE -> listOf(.25f, .5f, .75f).forEach { circle(Offset(w * .5f, h * it), stroke * .7f, filled = true) }
        MinduelGlyph.CHECK -> { line(Offset(w * .18f, h * .52f), Offset(w * .42f, h * .74f)); line(Offset(w * .42f, h * .74f), Offset(w * .82f, h * .26f)) }
        MinduelGlyph.INFO, MinduelGlyph.HELP -> {
            circle(Offset(w * .5f, h * .5f), w * .38f)
            if (glyph == MinduelGlyph.INFO) {
                line(Offset(w * .5f, h * .43f), Offset(w * .5f, h * .70f)); circle(Offset(w * .5f, h * .27f), stroke * .55f, filled = true)
            } else {
                val path = Path().apply { moveTo(w * .34f, h * .35f); cubicTo(w * .36f, h * .16f, w * .70f, h * .17f, w * .70f, h * .39f); cubicTo(w * .70f, h * .55f, w * .51f, h * .53f, w * .51f, h * .66f) }
                drawPath(path, tint, style = Stroke(stroke, cap = StrokeCap.Round)); circle(Offset(w * .51f, h * .80f), stroke * .55f, filled = true)
            }
        }
        MinduelGlyph.PROFILE, MinduelGlyph.ACCOUNT -> { circle(Offset(w * .5f, h * .32f), w * .17f); val path = Path().apply { moveTo(w * .20f, h * .84f); cubicTo(w * .22f, h * .58f, w * .78f, h * .58f, w * .80f, h * .84f) }; drawPath(path, tint, style = Stroke(stroke, cap = StrokeCap.Round)) }
        MinduelGlyph.PEOPLE -> { circle(Offset(w * .40f, h * .34f), w * .14f); circle(Offset(w * .70f, h * .40f), w * .11f); line(Offset(w * .15f, h * .80f), Offset(w * .64f, h * .80f)); line(Offset(w * .20f, h * .80f), Offset(w * .25f, h * .62f)); line(Offset(w * .64f, h * .80f), Offset(w * .58f, h * .62f)); line(Offset(w * .66f, h * .61f), Offset(w * .84f, h * .76f)) }
        MinduelGlyph.SEARCH -> { circle(Offset(w * .43f, h * .42f), w * .27f); line(Offset(w * .63f, h * .63f), Offset(w * .86f, h * .86f)) }
        MinduelGlyph.MICROPHONE -> { drawRoundRect(tint, Offset(w * .34f, h * .12f), Size(w * .32f, h * .52f), androidx.compose.ui.geometry.CornerRadius(w * .16f), style = Stroke(stroke)); val path = Path().apply { moveTo(w * .20f, h * .45f); cubicTo(w * .20f, h * .80f, w * .80f, h * .80f, w * .80f, h * .45f) }; drawPath(path, tint, style = Stroke(stroke, cap = StrokeCap.Round)); line(Offset(w * .5f, h * .76f), Offset(w * .5f, h * .90f)); line(Offset(w * .32f, h * .90f), Offset(w * .68f, h * .90f)) }
        MinduelGlyph.LIGHTNING -> { val path = Path().apply { moveTo(w * .55f, h * .06f); lineTo(w * .18f, h * .55f); lineTo(w * .46f, h * .55f); lineTo(w * .38f, h * .94f); lineTo(w * .82f, h * .40f); lineTo(w * .54f, h * .40f); close() }; drawPath(path, tint) }
        MinduelGlyph.HOME -> { val path = Path().apply { moveTo(w * .12f, h * .48f); lineTo(w * .50f, h * .14f); lineTo(w * .88f, h * .48f); lineTo(w * .78f, h * .48f); lineTo(w * .78f, h * .86f); lineTo(w * .58f, h * .86f); lineTo(w * .58f, h * .62f); lineTo(w * .42f, h * .62f); lineTo(w * .42f, h * .86f); lineTo(w * .22f, h * .86f); lineTo(w * .22f, h * .48f); close() }; drawPath(path, tint) }
        MinduelGlyph.COMPASS -> {
            circle(Offset(w * .5f, h * .5f), w * .39f)
            val needle = Path().apply {
                moveTo(w * .70f, h * .27f)
                lineTo(w * .57f, h * .59f)
                lineTo(w * .28f, h * .72f)
                lineTo(w * .43f, h * .42f)
                close()
            }
            drawPath(needle, tint, style = Stroke(stroke * .85f, cap = StrokeCap.Round))
            circle(Offset(w * .5f, h * .5f), stroke * .48f, filled = true)
        }
        MinduelGlyph.SHUFFLE -> {
            val descending = Path().apply {
                moveTo(w * .12f, h * .27f)
                cubicTo(w * .35f, h * .27f, w * .43f, h * .73f, w * .68f, h * .73f)
                lineTo(w * .84f, h * .73f)
            }
            val ascending = Path().apply {
                moveTo(w * .12f, h * .73f)
                cubicTo(w * .35f, h * .73f, w * .43f, h * .27f, w * .68f, h * .27f)
                lineTo(w * .84f, h * .27f)
            }
            drawPath(descending, tint, style = Stroke(stroke, cap = StrokeCap.Round))
            drawPath(ascending, tint, style = Stroke(stroke, cap = StrokeCap.Round))
            line(Offset(w * .70f, h * .59f), Offset(w * .84f, h * .73f))
            line(Offset(w * .84f, h * .73f), Offset(w * .70f, h * .87f))
            line(Offset(w * .70f, h * .13f), Offset(w * .84f, h * .27f))
            line(Offset(w * .84f, h * .27f), Offset(w * .70f, h * .41f))
        }
        MinduelGlyph.COMMUNITY -> {
            val roof = Path().apply { moveTo(w * .10f, h * .43f); lineTo(w * .50f, h * .10f); lineTo(w * .90f, h * .43f) }
            drawPath(roof, tint, style = Stroke(stroke, cap = StrokeCap.Round))
            val heart = Path().apply {
                moveTo(w * .50f, h * .42f)
                cubicTo(w * .34f, h * .32f, w * .34f, h * .18f, w * .50f, h * .28f)
                cubicTo(w * .66f, h * .18f, w * .66f, h * .32f, w * .50f, h * .42f)
                close()
            }
            drawPath(heart, tint)
            circle(Offset(w * .50f, h * .58f), w * .075f, filled = true)
            circle(Offset(w * .28f, h * .62f), w * .065f, filled = true)
            circle(Offset(w * .72f, h * .62f), w * .065f, filled = true)
            drawRoundRect(tint, Offset(w * .39f, h * .68f), Size(w * .22f, h * .20f), androidx.compose.ui.geometry.CornerRadius(w * .07f))
            drawRoundRect(tint, Offset(w * .17f, h * .71f), Size(w * .18f, h * .17f), androidx.compose.ui.geometry.CornerRadius(w * .06f))
            drawRoundRect(tint, Offset(w * .65f, h * .71f), Size(w * .18f, h * .17f), androidx.compose.ui.geometry.CornerRadius(w * .06f))
        }
        MinduelGlyph.HISTORY -> { circle(Offset(w * .5f, h * .52f), w * .36f); line(Offset(w * .5f, h * .52f), Offset(w * .5f, h * .28f)); line(Offset(w * .5f, h * .52f), Offset(w * .70f, h * .64f)) }
        MinduelGlyph.TROPHY -> { drawRect(tint, Offset(w * .32f, h * .18f), Size(w * .36f, h * .32f), style = Stroke(stroke)); line(Offset(w * .50f, h * .50f), Offset(w * .50f, h * .76f)); line(Offset(w * .32f, h * .82f), Offset(w * .68f, h * .82f)) }
        MinduelGlyph.NETWORK -> { for (index in 1..3) { val path = Path().apply { moveTo(w * (.5f - index * .13f), h * (.72f - index * .14f)); quadraticTo(w * .5f, h * (.48f - index * .11f), w * (.5f + index * .13f), h * (.72f - index * .14f)) }; drawPath(path, tint, style = Stroke(stroke, cap = StrokeCap.Round)) }; circle(Offset(w * .5f, h * .82f), stroke * .6f, filled = true) }
        MinduelGlyph.PRIVACY, MinduelGlyph.SECURITY -> { val path = Path().apply { moveTo(w * .5f, h * .08f); lineTo(w * .82f, h * .22f); lineTo(w * .78f, h * .61f); quadraticTo(w * .70f, h * .82f, w * .5f, h * .92f); quadraticTo(w * .30f, h * .82f, w * .22f, h * .61f); lineTo(w * .18f, h * .22f); close() }; drawPath(path, tint, style = Stroke(stroke, cap = StrokeCap.Round)); if (glyph == MinduelGlyph.PRIVACY) { line(Offset(w * .34f, h * .51f), Offset(w * .46f, h * .64f)); line(Offset(w * .46f, h * .64f), Offset(w * .69f, h * .38f)) } }
        MinduelGlyph.DELETE -> { drawRect(tint, Offset(w * .30f, h * .28f), Size(w * .40f, h * .55f), style = Stroke(stroke)); line(Offset(w * .22f, h * .22f), Offset(w * .78f, h * .22f)); line(Offset(w * .40f, h * .12f), Offset(w * .60f, h * .12f)); line(Offset(w * .42f, h * .40f), Offset(w * .42f, h * .70f)); line(Offset(w * .58f, h * .40f), Offset(w * .58f, h * .70f)) }
        MinduelGlyph.DOWNLOAD -> { line(Offset(w * .5f, h * .12f), Offset(w * .5f, h * .62f)); line(Offset(w * .32f, h * .46f), Offset(w * .5f, h * .64f)); line(Offset(w * .68f, h * .46f), Offset(w * .5f, h * .64f)); drawRoundRect(tint, Offset(w * .16f, h * .68f), Size(w * .68f, h * .20f), androidx.compose.ui.geometry.CornerRadius(stroke), style = Stroke(stroke)) }
        else -> {
            circle(Offset(w * .5f, h * .5f), w * .34f)
            when (glyph) {
                MinduelGlyph.BLOCK -> line(Offset(w * .25f, h * .25f), Offset(w * .75f, h * .75f))
                MinduelGlyph.REPORT -> { line(Offset(w * .34f, h * .18f), Offset(w * .34f, h * .82f)); line(Offset(w * .34f, h * .20f), Offset(w * .72f, h * .30f)); line(Offset(w * .72f, h * .30f), Offset(w * .34f, h * .46f)) }
                MinduelGlyph.EDIT -> { line(Offset(w * .30f, h * .70f), Offset(w * .70f, h * .30f)); line(Offset(w * .26f, h * .76f), Offset(w * .42f, h * .72f)) }
                else -> { line(Offset(w * .30f, h * .5f), Offset(w * .70f, h * .5f)); line(Offset(w * .5f, h * .30f), Offset(w * .5f, h * .70f)) }
            }
        }
    }
    }
}

@Composable
public fun MinduelTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = null, trailing: (@Composable () -> Unit)? = null): Unit = Row(
    modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(52.dp).minduelElevation(5.dp, CircleShape).background(MinduelPalette.Card, CircleShape).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
        MinduelGlyphIcon(MinduelGlyph.BACK, title, Modifier.size(26.dp), MinduelPalette.Ink)
    }
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(title, color = MinduelPalette.Ink, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 32.sp)
        if (subtitle != null) Text(subtitle, color = MinduelPalette.Ink.copy(alpha = .72f), fontFamily = LocalMinduelFontFamily.current, fontSize = 14.sp, lineHeight = 18.sp)
    }
    trailing?.invoke()
}

@Composable
public fun MinduelCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit): Unit = Column(
    modifier.minduelElevation(8.dp, RoundedCornerShape(32.dp), ambientColor = Color.Black.copy(alpha = .18f))
        .background(MinduelPalette.Card, RoundedCornerShape(32.dp)).padding(18.dp),
    content = content,
)

@Composable
public fun MinduelPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, glyph: MinduelGlyph? = null): Unit = Button(
    onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(22.dp), colors = ButtonDefaults.buttonColors(containerColor = MinduelPalette.PrimaryBlue),
) {
    if (glyph != null) { MinduelGlyphIcon(glyph, null, Modifier.size(22.dp), Color.White); Spacer(Modifier.size(10.dp)) }
    Text(text, fontFamily = LocalMinduelFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 18.sp)
}

@Composable
public fun MinduelLoadingOrMessage(loading: Boolean, message: String?, modifier: Modifier = Modifier, isError: Boolean = false, onRetry: (() -> Unit)? = null, retryLabel: String? = null): Unit = if (loading) {
    Box(modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MinduelPalette.Teal) }
} else if (message != null) {
    Column(modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = if (isError) MaterialTheme.colorScheme.error else MinduelPalette.DarkGreen, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        if (onRetry != null && retryLabel != null) { Spacer(Modifier.height(10.dp)); MinduelPrimaryButton(retryLabel, onRetry, Modifier.fillMaxWidth(.7f)) }
    }
} else Unit

public enum class MinduelNavigationItem { DISCOVER, MATCH, COMMUNITY, HISTORY, PROFILE }

internal fun navigationGlyph(item: MinduelNavigationItem): MinduelGlyph =
    when (item) {
        MinduelNavigationItem.DISCOVER -> MinduelGlyph.COMPASS
        MinduelNavigationItem.MATCH -> MinduelGlyph.SHUFFLE
        MinduelNavigationItem.COMMUNITY -> MinduelGlyph.COMMUNITY
        MinduelNavigationItem.HISTORY -> MinduelGlyph.HISTORY
        MinduelNavigationItem.PROFILE -> MinduelGlyph.PROFILE
    }

@Composable
public fun MinduelBottomNavigation(
    selected: MinduelNavigationItem,
    onSelected: (MinduelNavigationItem) -> Unit,
    labels: List<String>,
    modifier: Modifier = Modifier,
    enabledItems: Set<MinduelNavigationItem> = MinduelNavigationItem.entries.toSet(),
): Unit {
    val visibleItems = MinduelNavigationItem.entries
    Row(
        modifier
            .fillMaxWidth()
            .background(MinduelPalette.Card)
            .navigationBarsPadding()
            .heightIn(min = 76.dp)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        visibleItems.forEach { item ->
            val active = item == selected
            val enabled = item in enabledItems
            val label = labels.getOrElse(item.ordinal) { item.name }
            Box(
                Modifier
                    .size(if (active) 58.dp else 52.dp)
                    .then(if (active) Modifier.minduelElevation(6.dp, CircleShape).background(Color.White, CircleShape) else Modifier)
                    .semantics { this.selected = active; stateDescription = label }
                    .clickable(enabled = enabled, role = Role.Tab) { onSelected(item) },
                contentAlignment = Alignment.Center,
            ) {
                MinduelGlyphIcon(
                    navigationGlyph(item),
                    label,
                    Modifier.size(if (active) 36.dp else 31.dp),
                    MinduelPalette.PrimaryBlue.copy(alpha = if (enabled) 1f else .38f),
                )
            }
        }
    }
}
