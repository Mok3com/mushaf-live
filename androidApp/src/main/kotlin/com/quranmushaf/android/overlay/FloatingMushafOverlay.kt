package com.quranmushaf.android.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.quranmushaf.core.model.ActiveRecitationTarget
import com.quranmushaf.core.model.MushafPage
import com.quranmushaf.core.model.SurahCatalog
import com.quranmushaf.designsystem.MushafTheme
import com.quranmushaf.feature.mushaf.components.MushafPageView
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

enum class LiveAudioSourceMode {
    INTERNAL_PLAYBACK,
    MICROPHONE,
}

data class FloatingLiveState(
    val statusText: String = "جاري الاستماع للصوت الداخلي...",
    val sourceMode: LiveAudioSourceMode = LiveAudioSourceMode.INTERNAL_PLAYBACK,
    val activePage: MushafPage? = null,
    val activeTarget: ActiveRecitationTarget? = null,
    val darkMode: Boolean = true,
)

/**
 * Draggable, non-focus-stealing floating Mushaf window rendered over other apps
 * (YouTube, Telegram, WhatsApp, etc.) without pausing background-restricted apps.
 */
class FloatingMushafOverlay(
    private val context: Context,
    private val stateFlow: StateFlow<FloatingLiveState>,
    private val onToggleSource: () -> Unit,
    private val onOpenMainApp: () -> Unit,
    private val onClose: () -> Unit,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var overlayWindowParams: WindowManager.LayoutParams? = null

    fun show() {
        if (overlayView != null) return

        val owner = OverlayLifecycleOwner()
        owner.onCreate()
        lifecycleOwner = owner

        val displayMetrics = context.resources.displayMetrics
        val defaultWidth = (displayMetrics.widthPixels * 0.92f).roundToInt().coerceAtLeast(300)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            defaultWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = (displayMetrics.heightPixels * 0.08f).roundToInt()
        }
        overlayWindowParams = params

        val view = ComposeView(context).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setContent {
                val liveState by stateFlow.collectAsState()
                MushafTheme(darkTheme = liveState.darkMode) {
                    FloatingMushafCard(
                        state = liveState,
                        onDrag = { dx, dy ->
                            val lp = overlayWindowParams ?: return@FloatingMushafCard
                            lp.x += dx.roundToInt()
                            lp.y = (lp.y + dy.roundToInt()).coerceAtLeast(0)
                            runCatching { windowManager.updateViewLayout(this, lp) }
                        },
                        onToggleSource = onToggleSource,
                        onOpenMainApp = onOpenMainApp,
                        onClose = onClose,
                    )
                }
            }
        }

        overlayView = view
        windowManager.addView(view, params)
    }

    fun dismiss() {
        val view = overlayView ?: return
        overlayView = null
        runCatching { windowManager.removeView(view) }
        lifecycleOwner?.onDestroy()
        lifecycleOwner = null
        overlayWindowParams = null
    }
}

@Composable
private fun FloatingMushafCard(
    state: FloatingLiveState,
    onDrag: (Float, Float) -> Unit,
    onToggleSource: () -> Unit,
    onOpenMainApp: () -> Unit,
    onClose: () -> Unit,
) {
    var expanded by remember { mutableStateOf(true) }
    var cardAlpha by remember { mutableFloatStateOf(0.96f) }

    val target = state.activeTarget
    val headerTitle = if (target != null) {
        "${SurahCatalog.nameWithPrefix(target.ayahKey.surah)} • آية ${target.ayahKey.ayah.value} (ص ${target.page.value})"
    } else {
        state.statusText
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(cardAlpha),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 8.dp,
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Draggable header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = "اسحب للتحريك",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleSource,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (state.sourceMode == LiveAudioSourceMode.INTERNAL_PLAYBACK) {
                                Icons.Rounded.GraphicEq
                            } else {
                                Icons.Rounded.Mic
                            },
                            contentDescription = "تبديل مصدر الصوت (داخلي/ميكروفون)",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            cardAlpha = when {
                                cardAlpha > 0.9f -> 0.80f
                                cardAlpha > 0.7f -> 0.62f
                                else -> 0.96f
                            }
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Opacity,
                            contentDescription = "الشفافية",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore,
                            contentDescription = if (expanded) "تصغير" else "تكبير",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onOpenMainApp,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "فتح التطبيق",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "إغلاق المصحف العائم",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            val page = state.activePage
            if (page != null) {
                MushafPageView(
                    page = page,
                    activeTarget = target,
                    wordFontSize = if (expanded) 20.sp else 17.sp,
                    autoScrollEnabled = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (expanded) 250.dp else 96.dp)
                        .padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
                )
            } else {
                Text(
                    text = state.statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }
    }
}

private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    fun onCreate() {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    }
}
