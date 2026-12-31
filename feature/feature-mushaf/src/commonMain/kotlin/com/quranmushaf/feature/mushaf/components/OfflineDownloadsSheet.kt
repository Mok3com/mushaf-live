package com.quranmushaf.feature.mushaf.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quranmushaf.feature.mushaf.OfflineDownloadsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineDownloadsSheet(
    state: OfflineDownloadsState,
    onStartMushafDownload: () -> Unit,
    onCancelMushafDownload: () -> Unit,
    onStartWhisperDownload: () -> Unit,
    onCancelWhisperDownload: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "إدارة التحميل للعمل بدون إنترنت",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            OfflinePackCard(
                title = "المصحف الكامل بالتجويد الملون",
                subtitle = "${state.cachedMushafPages} / ${state.totalMushafPages} صفحة محفوظة على الجهاز",
                isReady = state.isFullMushafCached,
                isDownloading = state.isDownloadingMushaf,
                progress = state.mushafProgress,
                error = state.mushafError,
                onStart = onStartMushafDownload,
                onCancel = onCancelMushafDownload,
            )

            OfflinePackCard(
                title = "محرك التعرّف الصوتي العربي (TinyASR)",
                subtitle = when {
                    state.isWhisperModelReady -> "مدمج بالكامل داخل التطبيق وجاهز بدون إنترنت ✓"
                    state.isDownloadingWhisper && state.whisperCurrentFile != null ->
                        "جاري تجهيز ${state.whisperCurrentFile}..."
                    else -> "حزمة TinyASR العربية (~34 ميجابايت)"
                },
                isReady = state.isWhisperModelReady,
                isDownloading = state.isDownloadingWhisper,
                progress = state.whisperProgress,
                error = state.whisperError,
                onStart = onStartWhisperDownload,
                onCancel = onCancelWhisperDownload,
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OfflinePackCard(
    title: String,
    subtitle: String,
    isReady: Boolean,
    isDownloading: Boolean,
    progress: Float,
    error: String?,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                when {
                    isReady -> Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "مكتمل",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    isDownloading -> IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Close, contentDescription = "إلغاء التحميل")
                    }
                    else -> FilledTonalButton(onClick = onStart) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Text(
                            text = "تحميل",
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }

            if (isDownloading) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
