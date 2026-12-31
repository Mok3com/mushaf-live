package com.quranmushaf.feature.mushaf.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahInfo

/**
 * Fast 114-Surah index bottom sheet following jetpack-compose-performance
 * (mandatory primitive key + contentType in LazyColumn).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SurahJumpSheet(
    onSelectPage: (PageNumber) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        Text(
            text = "فهرس السور (١١٤ سورة)",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        HorizontalDivider()
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(
                items = SurahCatalog.all,
                key = { surah -> surah.number.value },
                contentType = { "surah_row" },
            ) { surah ->
                SurahIndexRow(
                    surah = surah,
                    onClick = {
                        onSelectPage(surah.startPage)
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun SurahIndexRow(
    surah: SurahInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${surah.number.value}. سورة ${surah.arabicName}",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = "${surah.ayahCount} آية • ص ${surah.startPage.value}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
