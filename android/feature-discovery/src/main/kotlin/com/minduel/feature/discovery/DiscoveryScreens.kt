@file:Suppress("FunctionName", "TooManyFunctions") // Cohesive discovery screen/components stay in one file.

package com.minduel.feature.discovery

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.LocalMinduelFontFamily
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
@Suppress("LongMethod") // Canvas/list/search alternatives share one authoritative discovery state.
public fun CompetitionDiscoveryScreen(
    state: DiscoveryUiState,
    onCompetitionSelected: (String) -> Unit,
    onSearch: (String) -> Unit,
    onRandomMatch: () -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var listMode by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val visibleItems =
        state.items.filter { item ->
            query.isBlank() || listOf(item.title, item.summary, item.category).any { it.contains(query.trim(), ignoreCase = true) }
        }
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(DISCOVERY_SCREEN_TAG)) {
        DiscoveryModeAndSearch(
            listMode = listMode,
            query = query,
            onModeChange = { listMode = it },
            onQueryChange = { value ->
                query = value.take(80)
                onSearch(query)
            },
        )
        if (listMode) {
            AccessibleCompetitionList(visibleItems, onCompetitionSelected, Modifier.weight(1f).fillMaxWidth())
        } else {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val positions =
                    listOf(
                        Alignment.TopCenter to Pair(0, 16),
                        Alignment.TopStart to Pair(10, 120),
                        Alignment.TopEnd to Pair(-8, 150),
                        Alignment.Center to Pair(0, -70),
                        Alignment.CenterStart to Pair(12, 85),
                        Alignment.CenterEnd to Pair(-10, 100),
                        Alignment.BottomCenter to Pair(0, -24),
                        Alignment.BottomStart to Pair(16, -8),
                    )
                // Only the bounded, on-screen projection is composed; only composed nodes can hit-test.
                visibleItems.take(8).forEachIndexed { index, item ->
                    val position = positions[index]
                    CompetitionBubble(
                        item = item,
                        index = index,
                        onClick = { onCompetitionSelected(item.competitionVersionId) },
                        modifier = Modifier.align(position.first).offset(x = position.second.first.dp, y = position.second.second.dp),
                    )
                }
                if (state.loading || visibleItems.isEmpty()) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource(R.drawable.discovery_construction), null, Modifier.size(110.dp))
                        Text(
                            if (state.loading) {
                                stringResource(R.string.discovery_loading)
                            } else {
                                state.message
                                    ?: stringResource(R.string.discovery_empty)
                            },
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
                                .background(MinduelPalette.Card, RoundedCornerShape(18.dp))
                                .padding(8.dp),
                    )
                }
                Image(
                    painterResource(R.drawable.discovery_icon_11),
                    stringResource(R.string.discovery_random),
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .size(58.dp)
                            .clickable(enabled = !state.queueBusy, role = Role.Button, onClick = onRandomMatch),
                )
            }
        }
        DiscoveryNavigation(onRandomMatch, onNavigation)
    }
}

@Composable
private fun DiscoveryModeAndSearch(
    listMode: Boolean,
    query: String,
    onModeChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
): Unit =
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeButton(stringResource(R.string.discovery_canvas), !listMode, { onModeChange(false) }, Modifier.weight(1f))
            ModeButton(stringResource(R.string.discovery_accessible_list), listMode, { onModeChange(true) }, Modifier.weight(1f))
        }
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle =
                androidx.compose.ui.text.TextStyle(
                    color = MinduelPalette.Ink,
                    fontFamily = LocalMinduelFontFamily.current,
                    fontSize = 17.sp,
                ),
            modifier =
                Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth()
                    .background(MinduelPalette.Card, RoundedCornerShape(20.dp))
                    .padding(14.dp),
            decorationBox = { inner ->
                if (query.isBlank()) Text(stringResource(R.string.discovery_search), color = Color.Gray)
                inner()
            },
        )
    }

@Composable
private fun ModeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
): Unit =
    Box(
        modifier
            .height(44.dp)
            .background(if (selected) MinduelPalette.PrimaryBlue else MinduelPalette.Card, RoundedCornerShape(20.dp))
            .clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) Color.White else MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold) }

@Composable
private fun AccessibleCompetitionList(
    competitions: List<DiscoveryCompetition>,
    onCompetitionSelected: (String) -> Unit,
    modifier: Modifier,
): Unit =
    LazyColumn(modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(competitions, key = { it.competitionVersionId }) { item ->
            val itemIndex = competitions.indexOf(item)
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag("competition-card-$itemIndex")
                    .background(MinduelPalette.Card, RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { onCompetitionSelected(item.competitionVersionId) }
                    .padding(16.dp),
            ) {
                Text(item.title, color = MinduelPalette.PrimaryBlue, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(item.summary, color = MinduelPalette.Ink, fontSize = 15.sp)
                Text(item.category, color = Color(0xFF08775C), fontSize = 13.sp)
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
                    .shadow(7.dp, RoundedCornerShape(28.dp))
                    .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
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
                    .shadow(7.dp, RoundedCornerShape(28.dp))
                    .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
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
                    .shadow(7.dp, RoundedCornerShape(28.dp))
                    .background(MinduelPalette.Card, RoundedCornerShape(28.dp))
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
                            .shadow(4.dp, RoundedCornerShape(24.dp))
                            .background(MinduelPalette.Card, RoundedCornerShape(24.dp))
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
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors =
        listOf(
            Color(0xFFFFB638),
            Color(0xFF0CB3B5),
            Color(0xFF9272E8),
            Color(0xFF3A7FE8),
            Color(0xFFFF594B),
            Color(0xFF5B32D4),
            Color(0xFFF35A97),
            Color(0xFF079B91),
        )
    val size = if (index == 0 || index == 5) 156.dp else 116.dp
    Column(
        modifier
            .size(size)
            .shadow(6.dp, RoundedCornerShape(45))
            .background(colors[index % colors.size], RoundedCornerShape(45))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painterResource(categoryIcon(item.category)),
            null,
            Modifier.size(
                if (size >
                    130.dp
                ) {
                    62.dp
                } else {
                    45.dp
                },
            ),
            contentScale = ContentScale.Fit,
        )
        Text(
            item.title,
            color = Color.White,
            fontFamily = LocalMinduelFontFamily.current,
            fontWeight = FontWeight.Bold,
            fontSize =
                if (size >
                    130.dp
                ) {
                    19.sp
                } else {
                    15.sp
                },
            textAlign = TextAlign.Center,
            maxLines = 3,
        )
    }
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
            ).shadow(6.dp, CircleShape)
            .background(MinduelPalette.Card, CircleShape)
            .clickable(role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) { Text("←", color = MinduelPalette.PrimaryBlue, fontSize = 34.sp, fontWeight = FontWeight.Bold) }

@Composable
private fun DiscoveryNavigation(
    onRandomMatch: () -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
): Unit =
    Row(
        Modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(MinduelPalette.Card)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Image(
            painterResource(R.drawable.discovery_scope),
            stringResource(R.string.cd_discovery_scope),
            Modifier.size(48.dp).clickable(role = Role.Tab) { onNavigation(MinduelNavigationItem.DISCOVER) },
        )
        NavigationGlyph(MinduelGlyph.SHUFFLE, stringResource(R.string.discovery_random), onRandomMatch)
        NavigationGlyph(MinduelGlyph.HISTORY, stringResource(R.string.discovery_history)) { onNavigation(MinduelNavigationItem.HISTORY) }
        NavigationGlyph(MinduelGlyph.PROFILE, stringResource(R.string.discovery_profile)) { onNavigation(MinduelNavigationItem.PROFILE) }
    }

@Composable
private fun NavigationGlyph(
    glyph: MinduelGlyph,
    label: String,
    onClick: () -> Unit,
): Unit =
    Box(
        Modifier.size(48.dp).clickable(role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MinduelGlyphIcon(glyph, label, Modifier.size(31.dp), MinduelPalette.PrimaryBlue)
    }
