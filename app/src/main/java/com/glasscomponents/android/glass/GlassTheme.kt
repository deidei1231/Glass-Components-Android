package com.glasscomponents.android.glass

import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

val LocalGlassDark = compositionLocalOf { false }
/** Global user transparency override (0f = dense frosted, 1f = crystal clear). */
val LocalGlassTransparency = compositionLocalOf { 0.55f }
/** When true, components apply [LocalGlassTransparency] dynamically; false uses each component's 1:1 default. */
val LocalGlassCustomTransparency = compositionLocalOf { false }

val glassIsDark: Boolean
    @Composable @ReadOnlyComposable get() = LocalGlassDark.current

@Composable
@ReadOnlyComposable
fun resolveGlassTint(defaultTint: Float): Float {
    if (!LocalGlassCustomTransparency.current) return defaultTint.coerceIn(0f, 1f)
    return (1f - LocalGlassTransparency.current.coerceIn(0f, 1f)).coerceIn(0f, 0.94f)
}

@Composable
@ReadOnlyComposable
fun resolveGlassSurfaceAlpha(defaultAlpha: Float): Float {
    if (!LocalGlassCustomTransparency.current) return defaultAlpha.coerceIn(0f, 1f)
    val t = LocalGlassTransparency.current.coerceIn(0f, 1f)
    return (0.96f - t * 0.66f).coerceIn(0.30f, 0.96f)
}

val GlassCanvas: Color
    @Composable @ReadOnlyComposable get() = if (glassIsDark) Color(0xff0b0d12) else Color(0xfff4f5f7)

val GlassInk: Color
    @Composable @ReadOnlyComposable get() = if (glassIsDark) Color(0xfff5f5f7) else Color(0xff171717)

val GlassSecondary: Color
    @Composable @ReadOnlyComposable get() = if (glassIsDark) Color(0xffa1a1aa) else Color(0xff52525b)

val GlassMuted: Color
    @Composable @ReadOnlyComposable get() = if (glassIsDark) Color(0xff8e8e93) else Color(0xff71717a)

@Composable
fun ProvideGlassTheme(
    dark: Boolean,
    transparency: Float = 0.55f,
    customTransparency: Boolean = false,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalGlassDark provides dark,
        LocalGlassTransparency provides transparency.coerceIn(0f, 1f),
        LocalGlassCustomTransparency provides customTransparency,
        content = content,
    )
}

@Composable
fun glassAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }.getOrDefault(true)
    }
}

@Composable
fun rememberGlassHaptic(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }
            Unit
        }
    }
}

fun outlineToPath(outline: Outline): Path = when (outline) {
    is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
    is Outline.Generic -> outline.path
}
