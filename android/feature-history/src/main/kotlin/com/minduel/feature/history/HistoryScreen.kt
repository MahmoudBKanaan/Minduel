package com.minduel.feature.history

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.minduel.core.designsystem.minduelElevation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minduel.core.designsystem.MinduelBottomNavigation
import com.minduel.core.designsystem.MinduelGlyph
import com.minduel.core.designsystem.MinduelGlyphIcon
import com.minduel.core.designsystem.MinduelNavigationItem
import com.minduel.core.designsystem.MinduelPalette

public const val HISTORY_SCREEN_TAG: String = "history-screen"

public enum class HistoryFilter { ALL, WIN, LOSS, DRAW }

public data class HistoryItemUi(
    val battleId: String,
    val date: String,
    val competition: String,
    val opponentAlias: String?,
    val outcome: HistoryFilter,
    val rawScore: Double,
    val adjustedScore: Double,
    val experience: Int? = null,
    val corrected: Boolean = false,
)

public data class HistoryUiState(
    val items: List<HistoryItemUi> = emptyList(),
    val selectedFilter: HistoryFilter = HistoryFilter.ALL,
    val cached: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val nextCursor: String? = null,
    val message: String? = null,
)

@Composable
public fun HistoryScreen(
    state: HistoryUiState,
    onFilter: (HistoryFilter) -> Unit,
    onBattle: (String) -> Unit,
    onRefresh: () -> Unit,
    onNavigation: (MinduelNavigationItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleItems = remember(state.items, state.selectedFilter) {
        state.items.filter { state.selectedFilter == HistoryFilter.ALL || it.outcome == state.selectedFilter }
    }
    Column(modifier.fillMaxSize().background(MinduelPalette.Background).testTag(HISTORY_SCREEN_TAG)) {
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header", contentType = "header") {
                Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.history_title), fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.history_subtitle), color = MinduelPalette.Ink.copy(alpha = .66f), fontSize = 16.sp)
                    }
                    RoundIcon(MinduelGlyph.HELP, stringResource(R.string.history_help)) {}
                }
            }
            item(key = "filters", contentType = "filters") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HistoryFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = state.selectedFilter == filter,
                            onClick = { onFilter(filter) },
                            label = { Text(stringResource(filter.labelRes()), fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (state.cached) {
                item(key = "cached", contentType = "status") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .minduelElevation(7.dp, RoundedCornerShape(32.dp))
                            .background(MinduelPalette.Teal.copy(alpha = .08f), RoundedCornerShape(32.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MinduelGlyphIcon(MinduelGlyph.DOWNLOAD, null, Modifier.size(30.dp), MinduelPalette.Teal)
                        Text(stringResource(R.string.history_cached), Modifier.weight(1f).padding(horizontal = 10.dp), fontSize = 13.sp)
                        RoundIcon(MinduelGlyph.REFRESH, stringResource(R.string.history_refresh), onRefresh)
                    }
                }
            }
            if (state.loading) {
                item(key = "loading", contentType = "status") {
                    Text(stringResource(R.string.history_loading), Modifier.fillMaxWidth().padding(24.dp))
                }
            }
            items(
                items = visibleItems,
                key = { it.battleId },
                contentType = { "battle" },
            ) { item ->
                HistoryCard(item) { onBattle(item.battleId) }
            }
            if (state.items.isEmpty()) {
                item(key = "empty", contentType = "status") {
                    Text(
                        state.message ?: stringResource(R.string.history_empty),
                        Modifier.fillMaxWidth().padding(vertical = 50.dp),
                        color = MinduelPalette.Ink.copy(alpha = .62f),
                    )
                }
            }
            item(key = "bottom-space", contentType = "spacer") { Spacer(Modifier.height(12.dp)) }
        }
        MinduelBottomNavigation(
            MinduelNavigationItem.HISTORY,
            onNavigation,
            listOf("Discover", "Match", "Community", "History", "Profile"),
        )
    }
}

@Composable
private fun HistoryCard(item: HistoryItemUi, onClick: () -> Unit): Unit = Row(
    Modifier.fillMaxWidth().minduelElevation(8.dp, RoundedCornerShape(32.dp)).background(Color.White, RoundedCornerShape(32.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val accent = when (item.outcome) {
        HistoryFilter.WIN -> MinduelPalette.Teal
        HistoryFilter.LOSS -> Color(0xFFFF5C52)
        else -> Color(0xFF8A8DA2)
    }
    Box(Modifier.size(58.dp).background(accent, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
        MinduelGlyphIcon(if (item.outcome == HistoryFilter.DRAW) MinduelGlyph.MORE else MinduelGlyph.TROPHY, null, Modifier.size(32.dp), Color.White)
    }
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(item.date, color = MinduelPalette.Ink.copy(alpha = .55f), fontSize = 12.sp)
        Text(item.competition, color = MinduelPalette.Teal, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(item.opponentAlias ?: stringResource(R.string.history_private_opponent), fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(stringResource(R.string.history_raw, item.rawScore), fontSize = 12.sp)
            Text(stringResource(R.string.history_adjusted, item.adjustedScore), fontSize = 12.sp)
        }
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(stringResource(item.outcome.labelRes()), color = accent, fontWeight = FontWeight.Bold)
        if (item.corrected) Text(stringResource(R.string.history_corrected), color = Color(0xFF6535D9), fontSize = 11.sp)
        item.experience?.let { Text(stringResource(R.string.history_experience, it), color = MinduelPalette.Teal, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp)) }
    }
}

@Composable
private fun RoundIcon(glyph: MinduelGlyph, label: String, onClick: () -> Unit): Unit = Box(
    Modifier.size(48.dp).background(Color.White, CircleShape).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { MinduelGlyphIcon(glyph, label, Modifier.size(25.dp)) }

private fun HistoryFilter.labelRes(): Int = when (this) {
    HistoryFilter.ALL -> R.string.history_all
    HistoryFilter.WIN -> R.string.history_win
    HistoryFilter.LOSS -> R.string.history_loss
    HistoryFilter.DRAW -> R.string.history_draw
}
