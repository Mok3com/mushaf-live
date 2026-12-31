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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * Renders a single Mushaf page with Tajweed coloring and exact vertical-center auto-scroll:
 * - Tracks the EXACT currently recited word ([ActiveRecitationTarget.wordKey]), falling back to
 *   [ActiveRecitationTarget.ayahKey], so even multi-line/long ayahs (like Ayat al-Kursi or Ayat al-Dayn)
 *   smoothly keep the currently recited part dead-center in BOTH Portrait and Landscape modes.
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
    var lastCenteredLine by remember(page.pageNumber) { mutableIntStateOf(-1) }

    LaunchedEffect(activeTarget?.wordKey, activeTarget?.ayahKey, page.pageNumber, autoScrollEnabled) {
        if (!autoScrollEnabled || activeTarget == null || activeTarget.page != page.pageNumber) {
            return@LaunchedEffect
        }

        // First locate the EXACT line containing the currently spoken word (handles long multi-line ayahs!)
        val wordLineIndex = activeTarget.wordKey?.let { wKey ->
            page.lines.indexOfFirst { line -> line.words.any { it.key == wKey } }
        } ?: -1

        val targetLineIndex = if (wordLineIndex >= 0) {
            wordLineIndex
        } else {
            page.lines.indexOfFirst { line ->
                line.words.any { it.key.ayahKey == activeTarget.ayahKey }
            }
        }

        if (targetLineIndex >= 0 && targetLineIndex != lastCenteredLine) {
            lastCenteredLine = targetLineIndex
            val activeItemIndex = targetLineIndex + 1 // Item 0 is the page header
            val layoutInfo = listState.layoutInfo
            val viewportHeight = layoutInfo.viewportSize.height
            val itemHeight = layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == activeItemIndex }?.size
                ?: layoutInfo.visibleItemsInfo.firstOrNull { it.index > 0 }?.size
                ?: 110
            val centerScrollOffset = -((viewportHeight - itemHeight) / 2).coerceAtLeast(0)
            listState.animateScrollToItem(
                index = activeItemIndex,
                scrollOffset = centerScrollOffset,
            )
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
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 140.dp, // Extra bottom breathing room so bottom lines can also scroll to center!
            ),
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
