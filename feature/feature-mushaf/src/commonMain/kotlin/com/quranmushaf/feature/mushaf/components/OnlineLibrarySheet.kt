package com.quranmushaf.feature.mushaf.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quranmushaf.core.model.OnlineAudioProvider
import com.quranmushaf.core.model.OnlineReciter
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.SurahNumber

/**
 * Free Online Quran Audio Library sheet:
 * Step 1: Pick a Reciter (with instant search across Quran.com word-synced reciters + MP3Quran.net catalog).
 * Step 2: Pick any Surah to stream immediately with live Mushaf sync.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineLibrarySheet(
    reciters: List<OnlineReciter>,
    isLoading: Boolean,
    error: String?,
    onLoadAllReciters: () -> Unit,
    onSelectReciterAndSurah: (OnlineReciter, SurahNumber) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedReciter by remember { mutableStateOf<OnlineReciter?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (reciters.size <= 12) {
            onLoadAllReciters()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val currentReciter = selectedReciter
            if (currentReciter == null) {
                Text(
                    text = "المكتبة الصوتية الأونلاين (مجانية)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "اختر القارئ ثم السورة للاستماع والمتابعة الفورية على المصحف",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث عن القارئ (مثلاً: الحصري، المنشاوي، العفاسي...)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (error != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                val filtered = remember(reciters, searchQuery) {
                    val q = searchQuery.trim()
                    if (q.isEmpty()) reciters
                    else reciters.filter {
                        it.arabicName.contains(q, ignoreCase = true) ||
                            it.styleLabel.contains(q, ignoreCase = true)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                ) {
                    items(filtered, key = { it.id }) { reciter ->
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = reciter.arabicName,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            supportingContent = { Text(reciter.styleLabel) },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (reciter.provider == OnlineAudioProvider.QURAN_COM_TIMED) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                )
                            },
                            trailingContent = {
                                if (reciter.provider == OnlineAudioProvider.QURAN_COM_TIMED) {
                                    AssistChip(
                                        onClick = {
                                            selectedReciter = reciter
                                            searchQuery = ""
                                        },
                                        label = { Text("تزامن فوري") },
                                    )
                                }
                            },
                            modifier = Modifier.clickable {
                                selectedReciter = reciter
                                searchQuery = ""
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = {
                        selectedReciter = null
                        searchQuery = ""
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع للقراء")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentReciter.arabicName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "اختر السورة للتشغيل الفوري",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث عن السورة (مثلاً: الكهف، البقرة، يس...)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))

                val surahs = remember(currentReciter, searchQuery) {
                    val q = searchQuery.trim()
                    SurahCatalog.all.filter { info ->
                        info.number.value in currentReciter.availableSurahs &&
                            (q.isEmpty() || info.arabicName.contains(q) || info.number.value.toString() == q)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                ) {
                    items(surahs, key = { it.number.value }) { surah ->
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = "${surah.number.value}. سورة ${surah.arabicName}",
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            supportingContent = {
                                Text("${surah.ayahCount} آية • صفحة ${surah.startPage.value}")
                            },
                            modifier = Modifier.clickable {
                                onSelectReciterAndSurah(currentReciter, surah.number)
                                onDismiss()
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
