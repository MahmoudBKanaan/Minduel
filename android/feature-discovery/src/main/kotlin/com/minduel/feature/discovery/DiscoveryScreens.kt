@file:Suppress("FunctionName", "TooManyFunctions") // Cohesive discovery screen/components stay in one file.

package com.minduel.feature.discovery

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
import com.minduel.core.designsystem.MinduelBottomNavigation
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import com.minduel.core.designsystem.MinduelNavigationItem
import com.minduel.core.designsystem.MinduelPalette

public const val DISCOVERY_SCREEN_TAG: String = "discovery-screen"
public const val COMPETITION_DETAILS_SCREEN_TAG: String = "competition-details-screen"

public data class DiscoveryCompetition(
    val competitionId: String,
    val competitionVersionId: String,
    val title: String,
    val summary: String,
    val category: String,
    val difficulty: String,
    val warnings: List<String>,
)

public data class DiscoveryUiState(
    val items: List<DiscoveryCompetition> = emptyList(),
    val activityBucket: String = "",
    val loading: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
    val queueBusy: Boolean = false,
)

public data class CompetitionDetailsUiState(
    val competitionVersionId: String = "",
    val title: String = "",
    val description: String = "",
    val examples: List<String> = emptyList(),
    val difficulty: String = "",
    val durationMinutes: Int = 0,
    val warnings: List<String> = emptyList(),
    val activityBucket: String = "",
    val joinable: Boolean = false,
    val loading: Boolean = false,
    val joining: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

@Composable
@Suppress("LongMethod") // Map gestures, overlays, and navigation share one authoritative discovery state.
public fun CompetitionDiscoveryScreen(
    state: DiscoveryUiState,
    onCompetitionSelected: (String) -> Unit,
    onRandomMatch: () -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(DISCOVERY_SCREEN_TAG)) {
        CompetitionMap(
            state = state,
            onCompetitionSelected = onCompetitionSelected,
            onRandomMatch = onRandomMatch,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        DiscoveryNavigation(onRandomMatch, onNavigation, randomEnabled = !state.queueBusy)
    }
}

@Composable
private fun CompetitionMap(
    state: DiscoveryUiState,
    onCompetitionSelected: (String) -> Unit,
    onRandomMatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by rememberSaveable { mutableFloatStateOf(0.72f) }
    var translationX by rememberSaveable { mutableFloatStateOf(0f) }
    var translationY by rememberSaveable { mutableFloatStateOf(0f) }
    val mapHeight = CompetitionMapLayout.height(state.items.size)
    val nodes = remember(state.items.map { it.competitionVersionId }) {
        CompetitionMapLayout.nodes(state.items.map { it.competitionVersionId })
    }
    val density = LocalDensity.current
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val transformState =
        rememberTransformableState { _, zoomChange, panChange, _ ->
            val nextScale = (scale * zoomChange).coerceIn(0.48f, 2.35f)
            val horizontalLimit = with(density) { CompetitionMapLayout.WIDTH.dp.toPx() } * nextScale * 0.62f
            val verticalLimit = with(density) { mapHeight.dp.toPx() } * nextScale * 0.62f
            scale = nextScale
            translationX = (translationX + panChange.x).coerceIn(-horizontalLimit, horizontalLimit)
            translationY = (translationY + panChange.y).coerceIn(-verticalLimit, verticalLimit)
        }
    val zoomInLabel = stringResource(R.string.discovery_zoom_in)
    val zoomOutLabel = stringResource(R.string.discovery_zoom_out)
    val recenterLabel = stringResource(R.string.discovery_recenter)
    val visibleNodes = remember(nodes, scale, translationX, translationY, viewportSize, density) {
        if (viewportSize == IntSize.Zero) {
            nodes
        } else {
            val contentWidthPx = with(density) { CompetitionMapLayout.WIDTH.dp.toPx() }
            val contentHeightPx = with(density) { mapHeight.dp.toPx() }
            val marginPx = with(density) { 180.dp.toPx() } / scale
            val centerX = contentWidthPx / 2f - translationX / scale
            val centerY = contentHeightPx / 2f - translationY / scale
            val halfWidth = viewportSize.width / (2f * scale) + marginPx
            val halfHeight = viewportSize.height / (2f * scale) + marginPx
            nodes.filter { node ->
                val nodeX = with(density) { node.centerX.dp.toPx() }
                val nodeY = with(density) { node.centerY.dp.toPx() }
                nodeX in (centerX - halfWidth)..(centerX + halfWidth) &&
                    nodeY in (centerY - halfHeight)..(centerY + halfHeight)
            }
        }
    }
    Box(
        modifier =
            modifier
                .clipToBounds()
                .semantics {
                    contentDescription = recenterLabel
                    customActions =
                        listOf(
                            CustomAccessibilityAction(zoomInLabel) {
                                scale = (scale * 1.25f).coerceAtMost(2.35f)
                                true
                            },
                            CustomAccessibilityAction(zoomOutLabel) {
                                scale = (scale / 1.25f).coerceAtLeast(0.48f)
                                true
                            },
                            CustomAccessibilityAction(recenterLabel) {
                                scale = 0.72f
                                translationX = 0f
                                translationY = 0f
                                true
                            },
                        )
                }.transformable(transformState)
                .onSizeChanged { viewportSize = it },
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                .requiredSize(CompetitionMapLayout.WIDTH.dp, mapHeight.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.translationX = translationX
                    this.translationY = translationY
                },
        ) {
            visibleNodes.forEach { node ->
                val item = state.items[node.itemIndex]
                CompetitionBubble(
                    item = item,
                    node = node,
                    activityBucket = state.activityBucket,
                    onClick = { onCompetitionSelected(item.competitionVersionId) },
                    modifier =
                        Modifier.offset(
                            x = (node.centerX - node.diameter / 2f).dp,
                            y = (node.centerY - node.diameter / 2f).dp,
                        ),
                )
            }
        }
        if (state.loading || state.items.isEmpty()) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .minduelElevation(8.dp, RoundedCornerShape(32.dp))
                    .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(painterResource(R.drawable.discovery_construction), null, Modifier.size(110.dp))
                Text(
                    if (state.loading) stringResource(R.string.discovery_loading) else state.message ?: stringResource(R.string.discovery_empty),
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (state.message != null && state.items.isNotEmpty()) {
            Text(
                state.message,
                color = if (state.isError) Color(0xFFB3261E) else Color(0xFF08775C),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 76.dp, vertical = 22.dp)
                        .minduelElevation(7.dp, RoundedCornerShape(28.dp))
                        .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
                        .padding(8.dp),
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .size(58.dp)
                .minduelElevation(7.dp, CircleShape)
                .background(MinduelPalette.PrimaryBlue, CircleShape)
                .clickable(enabled = !state.queueBusy, role = Role.Button, onClick = onRandomMatch),
            contentAlignment = Alignment.Center,
        ) {
            MinduelGlyphIcon(
                MinduelGlyph.LIGHTNING,
                stringResource(R.string.discovery_random),
                Modifier.size(32.dp),
                Color.White,
            )
        }
    }
}

@Composable
@Suppress("LongMethod") // Details and queue admission state render as one semantic screen.
public fun CompetitionDetailsScreen(
    state: CompetitionDetailsUiState,
    onBack: () -> Unit,
    onJoin: () -> Unit,
    onRandomMatch: () -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(COMPETITION_DETAILS_SCREEN_TAG)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            CompetitionDetailsHeader(onBack = onBack)
            Image(
                painterResource(R.drawable.competition_hero),
                stringResource(R.string.cd_competition_hero),
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().height(190.dp),
            )
            Column(
                Modifier
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .minduelElevation(8.dp, RoundedCornerShape(32.dp))
                    .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
                    .padding(18.dp),
            ) {
                Text(
                    state.title,
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                )
                Text(
                    state.description,
                    color = MinduelPalette.Ink,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                )
                if (state.warnings.isNotEmpty()) {
                    Text(
                        stringResource(R.string.competition_warnings, state.warnings.joinToString(", ")),
                        color = Color(0xFF9A4B00),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            Row(
                Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .height(96.dp)
                    .minduelElevation(8.dp, RoundedCornerShape(32.dp))
                    .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Metric(R.drawable.competition_detail_icon_01, stringResource(R.string.competition_difficulty, state.difficulty))
                Metric(R.drawable.competition_detail_icon_02, stringResource(R.string.competition_duration, state.durationMinutes))
                Metric(R.drawable.competition_detail_icon_03, stringResource(R.string.competition_activity, state.activityBucket))
            }
            Column(
                Modifier
                    .padding(horizontal = 24.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .minduelElevation(8.dp, RoundedCornerShape(32.dp))
                    .background(MinduelPalette.Card, RoundedCornerShape(32.dp))
                    .padding(16.dp),
            ) {
                Text(
                    stringResource(R.string.competition_samples),
                    color = MinduelPalette.PrimaryBlue,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontWeight = FontWeight.Bold,
                    fontSize = 27.sp,
                )
                state.examples.take(3).forEach { example ->
                    Box(
                        Modifier
                            .padding(top = 8.dp)
                            .fillMaxWidth()
                            .minduelElevation(7.dp, RoundedCornerShape(28.dp))
                            .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                    ) {
                        Text(
                            example,
                            color = MinduelPalette.Ink,
                            fontFamily = LocalMinduelFontFamily.current,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                    }
                }
            }
            if (state.message != null) {
                Text(
                    state.message,
                    color = if (state.isError) Color(0xFFB3261E) else Color(0xFF08775C),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp),
                )
            }
            Image(
                painterResource(R.drawable.competition_join_button),
                contentDescription =
                    if (state.joining) {
                        stringResource(
                            R.string.competition_joining,
                        )
                    } else {
                        stringResource(R.string.competition_join)
                    },
                contentScale = ContentScale.FillWidth,
                modifier =
                    Modifier
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .height(62.dp)
                        .testTag("competition-join")
                        .clickable(enabled = state.joinable && !state.joining, role = Role.Button, onClick = onJoin),
            )
        }
        DiscoveryNavigation(onRandomMatch, onNavigation)
    }
}

@Composable
private fun CompetitionDetailsHeader(onBack: () -> Unit): Unit =
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleBack(onBack)
        Text(
            stringResource(R.string.competition_details),
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 31.sp,
            modifier = Modifier.padding(start = 16.dp),
        )
    }

@Composable
private fun CompetitionBubble(
    item: DiscoveryCompetition,
    node: CompetitionMapNode,
    activityBucket: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val size = node.diameter.dp
    val activity = localizedActivity(activityBucket)
    val description = stringResource(R.string.discovery_competition_description, item.title, item.category, activity)
    Column(
        modifier
            .size(size)
            .testTag("competition-card-${node.itemIndex}")
            .minduelElevation(7.dp, competitionShape(node.shapeVariant))
            .background(competitionColors[node.colorIndex], competitionShape(node.shapeVariant))
            .semantics(mergeDescendants = true) {
                contentDescription = description
                stateDescription = activity
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ActivityStatus(activityBucket)
        Image(
            painterResource(categoryIcon(item.category)),
            null,
            Modifier.size(size * 0.34f),
            contentScale = ContentScale.Fit,
        )
        Text(
            item.title,
            color = Color.White,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = if (node.diameter >= 220f) 24.sp else 19.sp,
            lineHeight = if (node.diameter >= 220f) 26.sp else 21.sp,
            textAlign = TextAlign.Center,
            maxLines = 3,
        )
    }
}

private val competitionColors: List<Color> =
    listOf(
        Color(0xFFFFB238),
        Color(0xFF0AAEB1),
        Color(0xFF8E70E8),
        Color(0xFF397FE7),
        Color(0xFFFF5B4E),
        Color(0xFF5A34D6),
        Color(0xFFF15996),
        Color(0xFF079B91),
    )

private fun competitionShape(variant: Int): Shape =
    when (variant % 4) {
        0 -> RoundedCornerShape(topStartPercent = 48, topEndPercent = 42, bottomEndPercent = 50, bottomStartPercent = 38)
        1 -> RoundedCornerShape(topStartPercent = 38, topEndPercent = 50, bottomEndPercent = 42, bottomStartPercent = 48)
        2 -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 36, bottomEndPercent = 46, bottomStartPercent = 44)
        else -> RoundedCornerShape(topStartPercent = 43, topEndPercent = 48, bottomEndPercent = 37, bottomStartPercent = 50)
    }

@Composable
private fun ActivityStatus(activityBucket: String) {
    val statusColor =
        when (activityBucket.uppercase()) {
            "ACTIVE" -> Color(0xFF4BE49B)
            "MODERATE" -> Color(0xFFFFCF22)
            else -> Color(0xFF8B1010)
        }
    Row(
        modifier = Modifier.height(28.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.padding(top = 1.dp).size(11.dp).minduelElevation(3.dp, CircleShape).background(statusColor, CircleShape))
        Canvas(Modifier.size(width = 24.dp, height = 23.dp)) {
            val barWidth = size.width * 0.2f
            listOf(0.34f, 0.62f, 0.94f).forEachIndexed { index, fraction ->
                val left = size.width * (0.05f + index * 0.31f)
                drawLine(
                    color = Color.White,
                    start = androidx.compose.ui.geometry.Offset(left, size.height),
                    end = androidx.compose.ui.geometry.Offset(left + barWidth, size.height * (1f - fraction)),
                    strokeWidth = barWidth,
                    cap = StrokeCap.Square,
                )
            }
        }
    }
}

@Composable
private fun localizedActivity(activityBucket: String): String =
    when (activityBucket.uppercase()) {
        "ACTIVE" -> stringResource(R.string.discovery_activity_active)
        "MODERATE" -> stringResource(R.string.discovery_activity_moderate)
        else -> stringResource(R.string.discovery_activity_quiet)
    }

@DrawableRes
private fun categoryIcon(category: String): Int =
    when (category.lowercase()) {
        "science" -> R.drawable.discovery_icon_03
        "society", "social" -> R.drawable.discovery_icon_02
        "culture", "arts" -> R.drawable.discovery_icon_04
        "philosophy" -> R.drawable.discovery_icon_05
        "creativity", "creative" -> R.drawable.discovery_icon_09
        "technology", "tech" -> R.drawable.discovery_icon_13
        "religion" -> R.drawable.discovery_icon_14
        "daily life", "dailylife", "lifestyle" -> R.drawable.discovery_icon_10
        else -> R.drawable.discovery_icon_12
    }

@Composable private fun Metric(
    icon: Int,
    label: String,
): Unit =
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(painterResource(icon), null, Modifier.size(43.dp), contentScale = ContentScale.Fit)
        Text(
            label,
            color = MinduelPalette.PrimaryBlue,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
        )
    }

@Composable private fun CircleBack(onBack: () -> Unit): Unit =
    Box(
        Modifier
            .size(
                54.dp,
            ).minduelElevation(6.dp, CircleShape)
            .background(MinduelPalette.Card, CircleShape)
            .clickable(role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) { Text("←", color = MinduelPalette.PrimaryBlue, fontSize = 34.sp, fontWeight = FontWeight.Bold) }

@Composable
private fun DiscoveryNavigation(
    onRandomMatch: () -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    randomEnabled: Boolean = true,
): Unit {
    val enabledItems =
        if (randomEnabled) {
            MinduelNavigationItem.entries.toSet()
        } else {
            MinduelNavigationItem.entries.filterNot { it == MinduelNavigationItem.MATCH }.toSet()
        }
    MinduelBottomNavigation(
        selected = MinduelNavigationItem.DISCOVER,
        onSelected = { item ->
            if (item == MinduelNavigationItem.MATCH) onRandomMatch() else onNavigation(item)
        },
        labels =
            listOf(
                stringResource(R.string.discovery_home),
                stringResource(R.string.discovery_random),
                stringResource(R.string.discovery_community),
                stringResource(R.string.discovery_history),
                stringResource(R.string.discovery_profile),
            ),
        enabledItems = enabledItems,
    )
}
