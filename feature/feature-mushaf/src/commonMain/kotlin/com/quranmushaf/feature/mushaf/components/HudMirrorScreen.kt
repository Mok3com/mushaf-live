package com.quranmushaf.feature.mushaf.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranmushaf.core.model.ActiveRecitationTarget
import com.quranmushaf.core.model.MushafLine
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.core.model.PlaybackStatus
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.designsystem.LocalMushafFontFamily
import kotlinx.coroutines.delay

private enum class HudColorPreset(
    val label: String,
    val primaryText: Color,
    val activeWord: Color,
    val activeWordBg: Color,
    val nextLineText: Color,
) {
    EMERALD_GLOW(
        label = "زمردي",
        primaryText = Color(0xFF4FFFB0),
        activeWord = Color(0xFFFFE066),
        activeWordBg = Color(0x38FFE066),
        nextLineText = Color(0xFF1D6E4B),
    ),
    WARM_AMBER(
        label = "ذهبي",
        primaryText = Color(0xFFFFD166),
        activeWord = Color(0xFFFFFFFF),
        activeWordBg = Color(0x33FFFFFF),
        nextLineText = Color(0xFF7D6226),
    ),
    PURE_WHITE(
        label = "أبيض",
        primaryText = Color(0xFFFFFFFF),
        activeWord = Color(0xFF4FFFB0),
        activeWordBg = Color(0x334FFFB0),
        nextLineText = Color(0xFF6B7280),
    ),
}

private data class HudDisplaySlice(
    val headerLabel: String,
    val activeLine: MushafLine?,
    val nextLine: MushafLine?,
)

/**
 * Car Windshield Head-Up Display (HUD / Mirror Mode):
 * - Pure OLED black (#000000) background so nothing blocks the driver's road view.
 * - Vertical mirror flip (`scaleY = -1f`) by default so the windshield reflection reads right-side up.
 * - Distraction-free focus: displays ONLY the active recited line (extra-large) + dim preview of next line.
 * - Auto-hides controls after 3.5 seconds; tap anywhere to reveal/adjust brightness, font size, or flip axis.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HudMirrorScreen(
    page: MushafPage?,
    activeTarget: ActiveRecitationTarget?,
    playbackStatus: PlaybackStatus,
    onTogglePlayPause: () -> Unit,
    onExitHud: () -> Unit,
    onBrightnessChange: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var flipVertical by rememberSaveable { mutableStateOf(true) }
    var flipHorizontal by rememberSaveable { mutableStateOf(false) }
    var hudFontSp by rememberSaveable { mutableFloatStateOf(36f) }
    var presetOrdinal by rememberSaveable { mutableIntStateOf(0) }
    var hudBrightness by rememberSaveable { mutableFloatStateOf(0.90f) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    val preset = HudColorPreset.entries[presetOrdinal % HudColorPreset.entries.size]
    val mushafFont = LocalMushafFontFamily.current

    // Apply initial HUD brightness and auto-hide controls after 3.5 seconds of inactivity
    LaunchedEffect(hudBrightness) {
        onBrightnessChange?.invoke(hudBrightness)
    }
    LaunchedEffect(controlsVisible, interactionTick) {
        if (controlsVisible) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    val slice = remember(page, activeTarget) {
        buildHudDisplaySlice(page, activeTarget)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                controlsVisible = !controlsVisible
                if (controlsVisible) interactionTick++
            },
    ) {
        // Mirrored HUD projection content (pure black background + glowing Quran text only)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleY = if (flipVertical) -1f else 1f
                    scaleX = if (flipHorizontal) -1f else 1f
                }
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = slice,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
                label = "hudActiveLineTransition",
            ) { targetSlice ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = targetSlice.headerLabel,
                        color = preset.primaryText.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    val line = targetSlice.activeLine
                    if (line != null) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                        ) {
                            for (word in line.words) {
                                val isWordActive = activeTarget?.wordKey == word.key
                                val isAyahActive = activeTarget?.ayahKey == word.key.ayahKey
                                val textColor = when {
                                    isWordActive -> preset.activeWord
                                    isAyahActive || activeTarget == null -> preset.primaryText
                                    else -> preset.nextLineText
                                }
                                Text(
                                    text = word.uthmaniText,
                                    fontFamily = mushafFont,
                                    fontSize = hudFontSp.sp,
                                    lineHeight = (hudFontSp * 1.45f).sp,
                                    color = textColor,
                                    fontWeight = if (isWordActive) FontWeight.Bold else FontWeight.Normal,
                                    modifier = if (isWordActive) {
                                        Modifier
                                            .background(preset.activeWordBg, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    } else {
                                        Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                                    },
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "شغّل أي تلاوة لبدء العرض على الزجاج الأمامي",
                            color = preset.primaryText,
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                        )
                    }

                    val nextLine = targetSlice.nextLine
                    if (nextLine != null) {
                        Spacer(modifier = Modifier.height(18.dp))
                        val previewText = nextLine.words.joinToString(" ") { it.uthmaniText }
                        Text(
                            text = previewText,
                            fontFamily = mushafFont,
                            fontSize = (hudFontSp * 0.68f).sp,
                            lineHeight = (hudFontSp * 1.0f).sp,
                            color = preset.nextLineText,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }
        }

        // Auto-hiding unmirrored control bar (always readable normally when user taps screen)
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(240)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xDD111917),
                tonalElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "وضع المرآة (HUD) • ضع الهاتف بثبات على التابلوه وتجنّب لمسه أثناء القيادة",
                        color = Color(0xFFA9C2B9),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            onTogglePlayPause()
                            interactionTick++
                        }) {
                            Icon(
                                imageVector = if (playbackStatus == PlaybackStatus.PLAYING) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = "تشغيل / إيقاف",
                                tint = preset.primaryText,
                            )
                        }
                        IconButton(onClick = {
                            flipVertical = !flipVertical
                            interactionTick++
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = "عكس رأسي للزجاج الأمامي",
                                tint = if (flipVertical) preset.primaryText else Color.Gray,
                            )
                        }
                        IconButton(onClick = {
                            flipHorizontal = !flipHorizontal
                            interactionTick++
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Flip,
                                contentDescription = "عكس أفقي",
                                tint = if (flipHorizontal) preset.primaryText else Color.Gray,
                            )
                        }
                        IconButton(onClick = {
                            hudFontSp = (hudFontSp - 4f).coerceAtLeast(24f)
                            interactionTick++
                        }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "تصغير الخط", tint = Color.White)
                        }
                        IconButton(onClick = {
                            hudFontSp = (hudFontSp + 4f).coerceAtMost(52f)
                            interactionTick++
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = "تكبير الخط", tint = Color.White)
                        }
                        IconButton(onClick = {
                            presetOrdinal = (presetOrdinal + 1) % HudColorPreset.entries.size
                            interactionTick++
                        }) {
                            Icon(Icons.Rounded.ColorLens, contentDescription = "لون HUD", tint = preset.primaryText)
                        }
                        IconButton(onClick = onExitHud) {
                            Icon(Icons.Rounded.Close, contentDescription = "إغلاق وضع المرآة", tint = Color(0xFFFF6B6B))
                        }
                    }

                    if (onBrightnessChange != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BrightnessHigh,
                                contentDescription = "السطوع",
                                tint = Color(0xFFFFD166),
                            )
                            Slider(
                                value = hudBrightness,
                                onValueChange = {
                                    hudBrightness = it.coerceIn(0.15f, 1.0f)
                                    interactionTick++
                                },
                                valueRange = 0.15f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = preset.primaryText,
                                    activeTrackColor = preset.primaryText,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildHudDisplaySlice(
    page: MushafPage?,
    activeTarget: ActiveRecitationTarget?,
): HudDisplaySlice {
    if (page == null || page.lines.isEmpty()) {
        return HudDisplaySlice(
            headerLabel = "وضع المرآة للسيارة (HUD)",
            activeLine = null,
            nextLine = null,
        )
    }

    val lineIndex = if (activeTarget != null && activeTarget.page == page.pageNumber) {
        val byWord = activeTarget.wordKey?.let { wk ->
            page.lines.indexOfFirst { line -> line.words.any { it.key == wk } }
        } ?: -1
        if (byWord >= 0) byWord
        else page.lines.indexOfFirst { line -> line.words.any { it.key.ayahKey == activeTarget.ayahKey } }
    } else {
        0
    }.coerceIn(0, page.lines.lastIndex)

    val header = if (activeTarget != null) {
        "${SurahCatalog.nameWithPrefix(activeTarget.ayahKey.surah)} • آية ${activeTarget.ayahKey.ayah.value}"
    } else {
        "${page.surahArabicName} • صفحة ${page.pageNumber.value}"
    }

    return HudDisplaySlice(
        headerLabel = header,
        activeLine = page.lines[lineIndex],
        nextLine = page.lines.getOrNull(lineIndex + 1),
    )
}
