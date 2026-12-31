package com.quranmushaf.feature.mushaf.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranmushaf.core.model.ActiveRecitationTarget
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.designsystem.LocalTajweedColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MushafPageView(
    page: MushafPage,
    activeTarget: ActiveRecitationTarget?,
    modifier: Modifier = Modifier,
    wordFontSize: TextUnit = 23.sp,
) {
    val palette = LocalTajweedColors.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = palette.pageBackground,
        border = BorderStroke(1.5.dp, palette.pageBorder),
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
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

            for (line in page.lines) {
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
