package com.quranmushaf.feature.mushaf.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranmushaf.core.model.ActiveRecitationTarget
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.designsystem.LocalTajweedColors

/**
 * Renders a single Mushaf page with Tajweed coloring and smart auto-scroll:
 * whenever [activeTarget] advances (or jumps backward when the reciter repeats an earlier ayah),
 * the page smoothly scrolls to keep the active ayah comfortably inside the visible viewport.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MushafPageView(
    page: MushafPage,
    activeTarget: ActiveRecitationTarget?,
    modifier: Modifier = Modifier,
    wordFontSize: TextUnit = 23.sp,
    autoScrollEnabled: Boolean = true,
) {
    val palette = LocalTajweedColors.current
    val listState = rememberLazyListState()

    LaunchedEffect(activeTarget?.ayahKey, page.pageNumber, autoScrollEnabled) {
        if (!autoScrollEnabled || activeTarget == null || activeTarget.page != page.pageNumber) {
            return@LaunchedEffect
        }
        val lineIndex = page.lines.indexOfFirst { line ->
            line.words.any { it.key.ayahKey == activeTarget.ayahKey }
        }
        if (lineIndex >= 0) {
            // Item 0 is the page header, so lineIndex + 1 is the active line;
            // scrolling to lineIndex keeps one line of context above the active ayah.
            val targetItem = lineIndex.coerceAtLeast(0)
            val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            val activeItemIndex = lineIndex + 1
            val isComfortablyVisible = visibleIndices.size >= 3 &&
                activeItemIndex > visibleIndices.first() &&
                activeItemIndex < visibleIndices.last()
            if (!isComfortablyVisible) {
                listState.animateScrollToItem(index = targetItem)
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = palette.pageBackground,
        border = BorderStroke(1.5.dp, palette.pageBorder),
        tonalElevation = 1.dp,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "header_${page.pageNumber.value}") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = page.surahArabicName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "الجزء ${page.juzNumber} • صفحة ${page.pageNumber.value}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = palette.pageBorder.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(12.dp))
            }

            itemsIndexed(
                items = page.lines,
                key = { idx, line -> "${page.pageNumber.value}_${line.lineNumber.value}_$idx" },
            ) { _, line ->
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.Center,
                ) {
                    for (word in line.words) {
                        val isAyahActive = activeTarget?.ayahKey == word.key.ayahKey
                        val isWordActive = activeTarget?.wordKey == word.key
                        TajweedWordText(
                            word = word,
                            isAyahActive = isAyahActive,
                            isWordActive = isWordActive,
                            fontSize = wordFontSize,
                        )
                    }
                }
            }
        }
    }
}
