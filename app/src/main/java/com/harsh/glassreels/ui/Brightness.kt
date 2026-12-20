package com.harsh.glassreels.ui

import android.content.Context
import android.provider.Settings
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioBottomToolbar
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Window-level brightness only (never touches the system setting). target = -1 means untouched. */
class BrightnessState {
    var target by mutableFloatStateOf(-1f)
    var show by mutableStateOf(false)
    var dragging by mutableStateOf(false)
    var window: Window? = null

    val level: Float get() = target.coerceIn(0f, 1f)

    fun current(ctx: Context): Float {
        val w = window?.attributes?.screenBrightness ?: -1f
        if (w >= 0f) return w
        return runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
    }

    fun begin(ctx: Context) { if (target < 0f) target = current(ctx); dragging = true; show = true }
    fun drag(delta: Float) { target = (target + delta).coerceIn(0.01f, 1f); show = true }
    fun end() { dragging = false }
    fun reset() {
        target = -1f; show = false; dragging = false
        window?.let { it.attributes = it.attributes.also { a -> a.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
    }

    /** Smooth transition + applying it to the window; call once, high in the tree. */
    @Composable
    fun Apply() {
        val animated by animateFloatAsState(if (target >= 0f) target else 0f, tween(110), label = "brightness")
        LaunchedEffect(animated, target) {
            if (target >= 0f) window?.let { w -> w.attributes = w.attributes.also { a -> a.screenBrightness = animated.coerceIn(0.01f, 1f) } }
        }
        LaunchedEffect(dragging, show) { if (!dragging && show) { delay(900); show = false } }
    }
}

/**
 * Left-side swipe zone: up = brighter, down = darker. It only covers the left ~30% between the top bar and the
 * bottom controls, so the reels swipe (right side), seek bar and buttons are never affected. Taps fall through.
 */
@Composable
fun BrightnessZone(state: BrightnessState, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Box(
        modifier.fillMaxWidth(0.30f).fillMaxHeight(0.5f).pointerInput(Unit) {
            detectVerticalDragGestures(
                onDragStart = { state.begin(ctx) },
                onDragEnd = { state.end() },
                onDragCancel = { state.end() },
            ) { change, dy ->
                change.consume()
                state.drag(-dy / (size.height * 0.9f))
            }
        },
    )
}

/** Floating glass capsule with the percentage. */
@Composable
fun BrightnessIndicator(state: BrightnessState, backdrop: Backdrop, modifier: Modifier = Modifier) {
    AnimatedVisibility(state.show && state.target >= 0f, modifier, enter = fadeIn(tween(120)), exit = fadeOut(tween(260))) {
        val colors = GlasmioTheme.colors
        GlasmioBottomToolbar(backdrop = backdrop) {
            SfIcon(if (state.level > 0.5f) "sun.max.fill" else "sun.min.fill", "Brightness", size = 22.dp)
            Box(Modifier.padding(horizontal = 12.dp).width(110.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(colors.tertiaryContent)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(state.level).background(colors.content))
            }
            Text("${(state.level * 100).roundToInt()}%", color = colors.content, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
