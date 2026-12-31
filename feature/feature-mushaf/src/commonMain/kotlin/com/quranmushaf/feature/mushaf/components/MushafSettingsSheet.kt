package com.quranmushaf.feature.mushaf.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.quranmushaf.core.model.SavedRecitationSession
import com.quranmushaf.core.model.TimeFormatter
import com.quranmushaf.core.model.Millis

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MushafSettingsSheet(
    darkReadingMode: Boolean,
    keepScreenOn: Boolean,
    autoScrollEnabled: Boolean,
    mujawwadModeEnabled: Boolean = false,
    playbackSpeed: Float,
    savedSession: SavedRecitationSession?,
    onToggleDarkMode: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleMujawwadMode: () -> Unit = {},
    onCycleSpeed: () -> Unit,
    onResumeSavedSession: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "إعدادات المصحف الحي",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            SettingToggleRow(
                title = "الوضع الليلي للقراءة",
                subtitle = "ألوان داكنة مريحة للعين مع وضوح أحكام التجويد والتظليل",
                checked = darkReadingMode,
                onCheckedChange = { onToggleDarkMode() },
            )

            SettingToggleRow(
                title = "إبقاء الشاشة مضاءة أثناء التلاوة",
                subtitle = "يمنع انطفاء الشاشة تلقائياً طالما الصوت قيد التشغيل",
                checked = keepScreenOn,
                onCheckedChange = { onToggleKeepScreenOn() },
            )

            SettingToggleRow(
                title = "التحرك والتمرير الآلي مع الآيات",
                subtitle = "يتابع السطر النشط ويقلب الصفحات للأمام وللخلف عند التكرار",
                checked = autoScrollEnabled,
                onCheckedChange = { onToggleAutoScroll() },
            )

            SettingToggleRow(
                title = "وضع التلاوة المجوّدة (المدود الطويلة)",
                subtitle = "قفل أقوى للسورة وتخطي سكتات التنفّس الطويلة لمتابعة التكرار بدقة",
                checked = mujawwadModeEnabled,
                onCheckedChange = { onToggleMujawwadMode() },
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "سرعة التلاوة الافتراضية",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "تُحفظ تلقائياً للجلسات القادمة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(onClick = onCycleSpeed) {
                    Text("${playbackSpeed}x")
                }
            }

            if (savedSession != null) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "آخر موضع محفوظ",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    val ayahInfo = if (savedSession.ayahNumber != null) {
                        " • آية ${savedSession.ayahNumber}"
                    } else {
                        ""
                    }
                    Text(
                        text = "${savedSession.displayName} (ص ${savedSession.pageNumber}$ayahInfo • ${TimeFormatter.formatDuration(Millis(savedSession.positionMs))})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = {
                            onResumeSavedSession()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("متابعة من حيث توقفت")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
