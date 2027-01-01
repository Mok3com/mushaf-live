package com.quranmushaf.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import com.quranmushaf.core.model.PageNumber
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.feature.mushaf.MushafIntent
import com.quranmushaf.feature.mushaf.MushafUiState
import com.quranmushaf.feature.mushaf.components.MushafPageView
import com.quranmushaf.feature.mushaf.components.MushafSettingsSheet
import com.quranmushaf.feature.mushaf.components.OfflineDownloadsSheet
import com.quranmushaf.feature.mushaf.components.OnlineLibrarySheet
import com.quranmushaf.feature.mushaf.components.RecitationPlayerBar
import com.quranmushaf.feature.mushaf.components.SurahJumpSheet

/**
 * Windows 11 Fluent Design 2 glassmorphic shell with Mica-inspired ambient glow,
 * smooth animated page transitions, collapsible navigation rail, and Always-on-Top floating mode.
 */
@Composable
fun WindowScope.WindowsFluentMushafShell(
    state: MushafUiState,
    isFloatingMode: Boolean,
    onToggleFloatingMode: () -> Unit,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    onPickAudio: () -> Unit,
    onIntent: (MushafIntent) -> Unit,
) {
    var showSurahSheet by remember { mutableStateOf(false) }
    var showOnlineSheet by remember { mutableStateOf(false) }
    var showOfflineSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var glassOpacity by remember { mutableFloatStateOf(0.95f) }

    val animatedAlpha by animateFloatAsState(
        targetValue = if (isFloatingMode) glassOpacity else 0.98f,
        animationSpec = tween(durationMillis = 240),
        label = "windowGlassAlpha",
    )

    val bgTop by animateColorAsState(
        targetValue = if (state.darkReadingMode) Color(0xFF0A1D17) else Color(0xFFF3F8F5),
        animationSpec = tween(420),
        label = "micaTop",
    )
    val bgBottom by animateColorAsState(
        targetValue = if (state.darkReadingMode) Color(0xFF06110E) else Color(0xFFE7F0EC),
        animationSpec = tween(420),
        label = "micaBottom",
    )
    val accentGlow by animateColorAsState(
        targetValue = if (state.darkReadingMode) Color(0x331AA074) else Color(0x220D6E52),
        animationSpec = tween(420),
        label = "accentGlow",
    )
    val goldGlow by animateColorAsState(
        targetValue = if (state.darkReadingMode) Color(0x22E0B453) else Color(0x1EC89B3C),
        animationSpec = tween(420),
        label = "goldGlow",
    )
    val glassBorderColor = if (state.darkReadingMode) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color(0xFF0D6E52).copy(alpha = 0.18f)
    }
    val glassSurfaceColor = MaterialTheme.colorScheme.surface.copy(
        alpha = if (state.darkReadingMode) 0.78f else 0.84f,
    )

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .alpha(animatedAlpha)
            .clip(RoundedCornerShape(if (isFloatingMode) 22.dp else 16.dp)),
        shape = RoundedCornerShape(if (isFloatingMode) 22.dp else 16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, glassBorderColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(listOf(bgTop, bgBottom)),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentGlow, Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.12f),
                            radius = size.maxDimension * 0.6f,
                        ),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(goldGlow, Color.Transparent),
                            center = Offset(size.width * 0.12f, size.height * 0.88f),
                            radius = size.maxDimension * 0.5f,
                        ),
                    )
                },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Custom Fluent 2 draggable glass title bar
                WindowDraggableArea {
                    FluentGlassTitleBar(
                        state = state,
                        isFloatingMode = isFloatingMode,
                        glassBorderColor = glassBorderColor,
                        onToggleFloatingMode = onToggleFloatingMode,
                        onCycleGlassOpacity = {
                            glassOpacity = when {
                                glassOpacity > 0.90f -> 0.82f
                                glassOpacity > 0.75f -> 0.68f
                                else -> 0.95f
                            }
                        },
                        onToggleDarkMode = { onIntent(MushafIntent.ToggleDarkReadingMode) },
                        onMinimize = onMinimize,
                        onToggleMaximize = onToggleMaximize,
                        onClose = onClose,
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = if (isFloatingMode) 8.dp else 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Collapsible Fluent Navigation Rail (auto-hides smoothly in Floating Glass Mode)
                    AnimatedVisibility(
                        visible = !isFloatingMode,
                        enter = fadeIn(tween(220)) + expandHorizontally(tween(240)),
                        exit = fadeOut(tween(180)) + shrinkHorizontally(tween(200)),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = glassSurfaceColor,
                            border = BorderStroke(1.dp, glassBorderColor),
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            NavigationRail(
                                containerColor = Color.Transparent,
                                modifier = Modifier.padding(vertical = 8.dp),
                            ) {
                                NavigationRailItem(
                                    selected = false,
                                    onClick = { showSurahSheet = true },
                                    icon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = "السور") },
                                    label = { Text("السور") },
                                )
                                NavigationRailItem(
                                    selected = false,
                                    onClick = { showOnlineSheet = true },
                                    icon = { Icon(Icons.Rounded.Public, contentDescription = "أونلاين") },
                                    label = { Text("أونلاين") },
                                )
                                NavigationRailItem(
                                    selected = false,
                                    onClick = onPickAudio,
                                    icon = { Icon(Icons.Rounded.AudioFile, contentDescription = "ملف") },
                                    label = { Text("ملف") },
                                )
                                NavigationRailItem(
                                    selected = false,
                                    onClick = { showOfflineSheet = true },
                                    icon = { Icon(Icons.Rounded.CloudDownload, contentDescription = "أوفلاين") },
                                    label = { Text("أوفلاين") },
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                NavigationRailItem(
                                    selected = false,
                                    onClick = { showSettingsSheet = true },
                                    icon = { Icon(Icons.Rounded.Settings, contentDescription = "إعدادات") },
                                    label = { Text("إعدادات") },
                                )
                            }
                        }
                    }

                    // Main Glass Mushaf Stage + Smooth Page Navigation + Player Bar
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Mushaf Page container with smooth AnimatedContent transition
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            AnimatedContent(
                                targetState = state.currentPageNumber,
                                transitionSpec = {
                                    val forward = targetState.value >= initialState.value
                                    val enter = fadeIn(tween(220)) + slideInHorizontally(tween(260)) { w ->
                                        if (forward) -w / 8 else w / 8
                                    }
                                    val exit = fadeOut(tween(180)) + slideOutHorizontally(tween(220)) { w ->
                                        if (forward) w / 8 else -w / 8
                                    }
                                    enter togetherWith exit
                                },
                                label = "mushafPageTransition",
                            ) { targetPageNum ->
                                val page = state.loadedPages[targetPageNum.value]
                                if (page != null) {
                                    MushafPageView(
                                        page = page,
                                        activeTarget = state.activeTarget,
                                        wordFontSize = if (isFloatingMode) 20.sp else 26.sp,
                                        autoScrollEnabled = state.autoScrollEnabled,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        shape = RoundedCornerShape(20.dp),
                                        color = glassSurfaceColor,
                                        border = BorderStroke(1.dp, glassBorderColor),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "صفحة ${targetPageNum.value} — جاري التحميل...",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            // Subtle glass page-turn pills (Next / Prev page)
                            if (!isFloatingMode) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    GlassPageNavPill(
                                        enabled = state.currentPageNumber.value > 1,
                                        onClick = {
                                            onIntent(MushafIntent.GoToPage(PageNumber((state.currentPageNumber.value - 1).coerceAtLeast(1))))
                                        },
                                        icon = Icons.Rounded.ChevronRight,
                                        contentDescription = "الصفحة السابقة",
                                        surfaceColor = glassSurfaceColor,
                                        borderColor = glassBorderColor,
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = glassSurfaceColor,
                                        border = BorderStroke(1.dp, glassBorderColor),
                                    ) {
                                        Text(
                                            text = "ص ${state.currentPageNumber.value} / 604",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        )
                                    }
                                    GlassPageNavPill(
                                        enabled = state.currentPageNumber.value < 604,
                                        onClick = {
                                            onIntent(MushafIntent.GoToPage(PageNumber((state.currentPageNumber.value + 1).coerceAtMost(604))))
                                        },
                                        icon = Icons.Rounded.ChevronLeft,
                                        contentDescription = "الصفحة التالية",
                                        surfaceColor = glassSurfaceColor,
                                        borderColor = glassBorderColor,
                                    )
                                }
                            }
                        }

                        // Glass Player Bar (compact & crisp in both Full and Floating modes)
                        RecitationPlayerBar(
                            activeTrack = state.activeTrack,
                            analysisState = state.analysisState,
                            playback = state.playback,
                            activeTarget = state.activeTarget,
                            savedSession = state.savedSession,
                            onPickAudio = onPickAudio,
                            onOpenOnlineLibrary = { showOnlineSheet = true },
                            onResumeSavedSession = { onIntent(MushafIntent.ResumeSavedSession) },
                            onTogglePlayPause = { onIntent(MushafIntent.TogglePlayPause) },
                            onSeekTo = { onIntent(MushafIntent.SeekTo(it)) },
                            onCycleSpeed = { onIntent(MushafIntent.CyclePlaybackSpeed) },
                            onToggleRepeatAyah = { onIntent(MushafIntent.ToggleRepeatAyah) },
                        )
                    }
                }
            }
        }
    }

    if (showSurahSheet) {
        SurahJumpSheet(
            onSelectPage = { onIntent(MushafIntent.GoToPage(it)) },
            onDismiss = { showSurahSheet = false },
        )
    }
    if (showOnlineSheet) {
        OnlineLibrarySheet(
            reciters = state.onlineReciters,
            isLoading = state.isLoadingOnlineReciters,
            error = state.onlineError,
            onLoadAllReciters = { onIntent(MushafIntent.LoadOnlineReciters) },
            onSelectReciterAndSurah = { reciter, surah ->
                onIntent(MushafIntent.PlayOnlineSurah(reciter, surah))
            },
            onDismiss = { showOnlineSheet = false },
        )
    }
    if (showOfflineSheet) {
        OfflineDownloadsSheet(
            state = state.offlineDownloads,
            onStartMushafDownload = { onIntent(MushafIntent.StartMushafDownload) },
            onCancelMushafDownload = { onIntent(MushafIntent.CancelMushafDownload) },
            onStartWhisperDownload = { onIntent(MushafIntent.StartWhisperDownload) },
            onCancelWhisperDownload = { onIntent(MushafIntent.CancelWhisperDownload) },
            onDismiss = { showOfflineSheet = false },
        )
    }
    if (showSettingsSheet) {
        MushafSettingsSheet(
            darkReadingMode = state.darkReadingMode,
            keepScreenOn = state.keepScreenOn,
            autoScrollEnabled = state.autoScrollEnabled,
            mujawwadModeEnabled = state.mujawwadModeEnabled,
            playbackSpeed = state.playback.speed,
            savedSession = state.savedSession,
            onToggleDarkMode = { onIntent(MushafIntent.ToggleDarkReadingMode) },
            onToggleKeepScreenOn = { onIntent(MushafIntent.ToggleKeepScreenOn) },
            onToggleAutoScroll = { onIntent(MushafIntent.ToggleAutoScroll) },
            onToggleMujawwadMode = { onIntent(MushafIntent.ToggleMujawwadMode) },
            onCycleSpeed = { onIntent(MushafIntent.CyclePlaybackSpeed) },
            onResumeSavedSession = { onIntent(MushafIntent.ResumeSavedSession) },
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun FluentGlassTitleBar(
    state: MushafUiState,
    isFloatingMode: Boolean,
    glassBorderColor: Color,
    onToggleFloatingMode: () -> Unit,
    onCycleGlassOpacity: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
) {
    val activeTitle = state.activeTarget?.let { target ->
        "${SurahCatalog.nameWithPrefix(target.ayahKey.surah)} • آية ${target.ayahKey.ayah.value}"
    } ?: state.currentPage?.surahArabicName ?: "المصحف الحي"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.52f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, glassBorderColor),
            ) {
                Text(
                    text = "المصحف الحي",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            AnimatedContent(
                targetState = activeTitle,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                label = "titleBarSurah",
            ) { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isFloatingMode) {
                IconButton(onClick = onCycleGlassOpacity, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Opacity,
                        contentDescription = "شفافية النافذة",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(onClick = onToggleFloatingMode, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "تثبيت فوق النوافذ (Ctrl+T)",
                    tint = if (isFloatingMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onToggleDarkMode, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (state.darkReadingMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "تبديل الوضع الليلي (Ctrl+D)",
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(onClick = onMinimize, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Minimize, contentDescription = "تصغير", modifier = Modifier.size(18.dp))
            }
            if (!isFloatingMode) {
                IconButton(onClick = onToggleMaximize, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.CropSquare, contentDescription = "تكبير", modifier = Modifier.size(16.dp))
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "إغلاق",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun GlassPageNavPill(
    enabled: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    surfaceColor: Color,
    borderColor: Color,
) {
    Surface(
        shape = CircleShape,
        color = surfaceColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.alpha(if (enabled) 1f else 0.4f),
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(20.dp))
        }
    }
}
