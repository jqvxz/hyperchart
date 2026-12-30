package com.hyperchart.dev.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Semantic motion tokens translated from transitions-ds for Jetpack Compose.
 * Respects Android's ANIMATOR_DURATION_SCALE reduced-motion setting.
 */
object MotionTokens {
    val SmoothOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val DrawerEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    val BouncePop = CubicBezierEasing(0.34f, 1.36f, 0.64f, 1f)

    const val OVERLAY_ENTER_MS = 250
    const val OVERLAY_EXIT_MS = 150
    const val SHEET_ENTER_MS = 400
    const val SHEET_EXIT_MS = 250
    const val TAB_SLIDE_MS = 250
    const val SWAP_MS = 150
    const val PRESS_MS = 80
    const val RELEASE_MS = 150

    const val PRESS_SCALE = 0.97f
    const val ICON_PRESS_SCALE = 0.95f

    fun <T> smoothTween(durationMs: Int = TAB_SLIDE_MS, reducedMotion: Boolean = false): TweenSpec<T> =
        tween(
            durationMillis = if (reducedMotion) 0 else durationMs,
            easing = SmoothOut
        )
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}
