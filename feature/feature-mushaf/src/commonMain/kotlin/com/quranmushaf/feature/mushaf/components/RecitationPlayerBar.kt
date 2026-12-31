package com.quranmushaf.feature.mushaf.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.quranmushaf.core.model.ActiveRecitationTarget
import com.quranmushaf.core.model.AnalysisState
import com.quranmushaf.core.model.AudioTrack
import com.quranmushaf.core.model.Millis
import com.quranmushaf.core.model.PlaybackSnapshot
import com.quranmushaf.core.model.PlaybackStatus
import com.quranmushaf.core.model.SavedRecitationSession
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.core.model.TimeFormatter

@Composable
fun RecitationPlayerBar(
    activeTrack: AudioTrack?,
    analysisState: AnalysisState,
    playback: PlaybackSnapshot,
    activeTarget: ActiveRecitationTarget?,
    savedSession: SavedRecitationSession? = null,
    onPickAudio: () -> Unit,
    onOpenOnlineLibrary: () -> Unit = {},
    onResumeSavedSession: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Millis) -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleRepeatAyah: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            if (activeTarget != null) {
                val surahLabel = SurahCatalog.nameWithPrefix(activeTarget.ayahKey.surah)
                Text(
                    text = "المتابعة الحية: $surahLabel • آية ${activeTarget.ayahKey.ayah.value} (ص ${activeTarget.page.value})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(4.dp))
            }

            if (analysisState is AnalysisState.Analyzing) {
                Text(
                    text = analysisState.stageLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { analysisState.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
            } else if (analysisState is AnalysisState.Failed) {
                Text(
                    text = analysisState.reason,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (activeTrack == null && savedSession != null) {
                OutlinedButton(
                    onClick = onResumeSavedSession,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null)
                    Text(
                        text = "متابعة: ${savedSession.displayName} (${TimeFormatter.formatDuration(Millis(savedSession.positionMs))})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = activeTrack?.displayName ?: "اختر تلاوة أوفلاين أو أونلاين",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onOpenOnlineLibrary) {
                    Icon(Icons.Rounded.Public, contentDescription = null)
                    Text(
                        text = "أونلاين",
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                FilledTonalButton(onClick = onPickAudio) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null)
                    Text(
                        text = "ملف",
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }

            if (activeTrack != null) {
                val maxDuration = playback.duration.value.coerceAtLeast(1L)
                val sliderValue = playback.position.value.coerceIn(0L, maxDuration).toFloat() / maxDuration.toFloat()

                Slider(
                    value = sliderValue,
                    onValueChange = { fraction ->
                        onSeekTo(Millis((fraction * maxDuration).toLong()))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = TimeFormatter.formatDuration(playback.position),
                        style = MaterialTheme.typography.labelSmall,
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = onCycleSpeed) {
                            Text("${playback.speed}x")
                        }
                        FilledIconButton(onClick = onTogglePlayPause) {
                            val isPlaying = playback.status == PlaybackStatus.PLAYING
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "إيقاف مؤقت" else "تشغيل",
                            )
                        }
                        FilledTonalIconToggleButton(
                            checked = playback.repeatCurrentAyah,
                            onCheckedChange = { onToggleRepeatAyah() },
                        ) {
                            Icon(Icons.Rounded.RepeatOne, contentDescription = "تكرار الآية")
                        }
                    }

                    Text(
                        text = TimeFormatter.formatDuration(playback.duration),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}
