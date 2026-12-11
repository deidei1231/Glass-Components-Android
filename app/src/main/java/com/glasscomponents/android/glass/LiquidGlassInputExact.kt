package com.glasscomponents.android.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.glasscomponents.android.R
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =================================================================================================
// Exact GlassInput + Gooey Clear Droplet + Field Shake (INPUT_SHAKE) + Error Pill (INPUT_ERROR)
// 1:1 Android Compose + AGSL port of:
//   - https://liquidglass.onemorethink.dev/docs/input (glass-input.tsx)
//   - engine.ts (`bodyShape`, `melt`, `SPRINGS.dropletOut`, `SPRINGS.dropletIn`, `uOutline`)
//   - glass-layer.tsx (lines 841–955 droplet bridge & dip math, `swell = false`)
// =================================================================================================

/** Exact size scale from glass-input.tsx (`sizes`). */
internal enum class ExactGlassInputSize(
    val height: Dp,
    val padH: Dp,
    val textSizeSp: Float,
    val iconSize: Dp,
) {
    SM(32.dp, 12.dp, 13.5f, 14.dp),
    MD(40.dp, 16.dp, 14.5f, 16.dp),
    LG(48.dp, 18.dp, 16f, 18.dp),
}

internal enum class ExactEmailValidity {
    EMPTY,
    INVALID,
    VALID,
}

/**
 * Exact constants & pure math helpers from `glass-input.tsx` and `engine.ts` (unit-testable).
 */
internal object ExactGlassInputMath {
    /** Gap between separated droplet and body as a share of height (DROPLET_GAP = 0.25). */
    const val DROPLET_GAP = 0.25f
    /** Total pullback share of height when droplet is apart (1.0 diameter + 0.25 gap). */
    const val APART = 1f + DROPLET_GAP

    /** SPRINGS.dropletOut: slow pinch-off with subtle overshoot. */
    const val DROPLET_OUT_OMEGA = 5f
    const val DROPLET_OUT_ZETA = 0.72f
    /** SPRINGS.dropletIn: snappy melt back into the body. */
    const val DROPLET_IN_OMEGA = 13f
    const val DROPLET_IN_ZETA = 0.70f

    /** INPUT_SHAKE: Lué Studio's exact horizontal shake keyframes (dp) and timing. */
    val SHAKE_KEYFRAMES_DP = floatArrayOf(0f, -2f, 2f, -2f, 2f, 0f)
    const val SHAKE_STEP_MS = 40 // 5 steps × 40ms = 200ms total
    val SHAKE_EASING = CubicBezierEasing(0.42f, 0f, 1f, 1f) // easeIn on each segment

    /** INPUT_ERROR: Lué Studio's exact pill entrance spring, hold, and blurred upward exit. */
    const val ERROR_FROM_Y_DP = 20f
    const val ERROR_FROM_SCALE = 0.9f
    const val ERROR_FROM_BLUR_DP = 4f
    const val ERROR_ENTER_BOUNCE = 0.2f
    const val ERROR_ENTER_VISUAL_DURATION = 0.2f
    const val ERROR_HIDE_AFTER_MS = 2000L
    const val ERROR_LEAVE_Y_DP = -20f
    const val ERROR_LEAVE_SCALE = 1.4f
    const val ERROR_LEAVE_BLUR_DP = 12f
    const val ERROR_LEAVE_MS = 300
    val ERROR_LEAVE_EASING = CubicBezierEasing(0f, 0f, 0.58f, 1f) // easeOut

    val DROPLET_EASING = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** Exact conversion from motion's `{ bounce, visualDuration }` (glass-input.tsx lines 142–145). */
    fun errorEnterOmega(): Float = (2.0 * PI / (ERROR_ENTER_VISUAL_DURATION * 1.2)).toFloat()
    fun errorEnterZeta(): Float = (1f - ERROR_ENTER_BOUNCE).coerceIn(0.05f, 1f)

    fun smoothstep(a: Float, b: Float, v: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Exact gooey bridge softness `k` in pixels from `glass-layer.tsx` lines 905–944:
     * - Opens smoothly as droplet separates (`0..0.15`), pinches cleanly (`0.8..1.0`).
     * - While melting back in (`closing -> 1`), caps `k <= 4 * dip` so the body's end never bulges!
     */
    fun dropletBridgePx(heightPx: Float, pullPx: Float, t: Float, closing: Float): Float {
        val clampedT = t.coerceIn(0f, 1.06f)
        val bridge = heightPx * 0.34f * smoothstep(0f, 0.15f, clampedT) * (1f - smoothstep(0.8f, 1f, clampedT))
        val hy = heightPx * 0.5f
        val dip = hypot(hy, pullPx * 0.5f) - hy
        val closedCap = min(bridge, 4f * dip)
        return bridge + (closedCap - bridge) * closing.coerceIn(0f, 1f)
    }

    private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun validateEmail(raw: String): ExactEmailValidity {
        val trimmed = raw.trim()
        return when {
            trimmed.isEmpty() -> ExactEmailValidity.EMPTY
            !EMAIL_REGEX.matches(trimmed) -> ExactEmailValidity.INVALID
            else -> ExactEmailValidity.VALID
        }
    }
}

internal data class ExactErrorPillEntry(
    val id: Int,
    val message: String,
    val leaving: Boolean = false,
)

/**
 * State holder for a Liquid Glass form field: coordinates the whole-field horizontal shake
 * (`INPUT_SHAKE`) and floating blurred error pill(s) (`INPUT_ERROR`) on the exact same frame!
 */
@Stable
internal class ExactGlassFieldState(
    private val scope: CoroutineScope,
    private val hideAfterMs: Long = ExactGlassInputMath.ERROR_HIDE_AFTER_MS,
) {
    val shakeOffsetDp = Animatable(0f)
    internal val pills = mutableStateListOf<ExactErrorPillEntry>()
    var errorShown by mutableStateOf(false)
        private set

    private var nextPillId = 0
    private var shakeJob: Job? = null
    private val hideJobs = mutableMapOf<Int, Job>()

    fun triggerError(message: String, shake: Boolean = true, animate: Boolean = true) {
        if (shake && animate) {
            shakeJob?.cancel()
            shakeJob = scope.launch {
                val steps = ExactGlassInputMath.SHAKE_KEYFRAMES_DP
                shakeOffsetDp.snapTo(steps[0])
                for (i in 1 until steps.size) {
                    shakeOffsetDp.animateTo(
                        targetValue = steps[i],
                        animationSpec = tween(
                            durationMillis = ExactGlassInputMath.SHAKE_STEP_MS,
                            easing = ExactGlassInputMath.SHAKE_EASING,
                        ),
                    )
                }
            }
        }

        // Mark any currently showing pill as leaving, and push the new pill into the same stack cell
        for (i in pills.indices) {
            if (!pills[i].leaving) {
                pills[i] = pills[i].copy(leaving = true)
            }
        }
        val id = ++nextPillId
        pills.add(ExactErrorPillEntry(id = id, message = message, leaving = false))
        refreshShown()

        if (hideAfterMs > 0L) {
            hideJobs[id]?.cancel()
            hideJobs[id] = scope.launch {
                delay(hideAfterMs)
                markLeaving(id)
            }
        }
    }

    fun clearError() {
        hideJobs.values.forEach { it.cancel() }
        hideJobs.clear()
        for (i in pills.indices) {
            if (!pills[i].leaving) {
                pills[i] = pills[i].copy(leaving = true)
            }
        }
        refreshShown()
    }

    internal fun markLeaving(id: Int) {
        val idx = pills.indexOfFirst { it.id == id }
        if (idx >= 0 && !pills[idx].leaving) {
            pills[idx] = pills[idx].copy(leaving = true)
            refreshShown()
        }
    }

    internal fun removePill(id: Int) {
        hideJobs.remove(id)?.cancel()
        pills.removeAll { it.id == id }
        refreshShown()
    }

    private fun refreshShown() {
        errorShown = pills.any { !it.leaving }
    }
}

@Composable
internal fun rememberExactGlassFieldState(
    hideAfterMs: Long = ExactGlassInputMath.ERROR_HIDE_AFTER_MS,
): ExactGlassFieldState {
    val scope = rememberCoroutineScope()
    return remember(scope, hideAfterMs) { ExactGlassFieldState(scope, hideAfterMs) }
}

/**
 * Field wrapper matching `<Field>` + `<GlassInputError>` in `glass-input.tsx`:
 * - Shakes the entire field (label + input + error pill) horizontally on invalid submit (`INPUT_SHAKE`).
 * - Hosts [ExactLiquidGlassInputError] in a zero-height anchor below the input so layout never jumps,
 *   while firing [onErrorShownChange] on the exact frame a pill enters or starts leaving.
 */
@Composable
internal fun ExactLiquidGlassField(
    state: ExactGlassFieldState,
    modifier: Modifier = Modifier,
    label: String? = null,
    onErrorShownChange: ((Boolean) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val dark = glassIsDark
    val latestShownChange = remember(onErrorShownChange) { onErrorShownChange }
    LaunchedEffect(state.errorShown) {
        latestShownChange?.invoke(state.errorShown)
    }

    Column(
        modifier = modifier.graphicsLayer {
            translationX = with(density) { state.shakeOffsetDp.value.dp.toPx() }
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!label.isNullOrEmpty()) {
            Text(
                text = label,
                color = if (dark) Color(0xfff5f5f5) else Color(0xff171717),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 14.dp),
            )
        }
        content()
        ExactLiquidGlassInputErrorHost(state = state)
    }
}

/**
 * Zero-height floating error pill host (`GlassInputError` in `glass-input.tsx`):
 * - Uses a custom zero-height `Layout` so the pill floats right below the field (`top = 4dp`)
 *   without shifting surrounding layout.
 * - Entering pill: spring `{ bounce = 0.2, visualDuration = 0.2 }` from `{ y = +20dp, scale = 0.9, blur = 4dp, alpha = 0 }`.
 * - Leaving pill: 300ms `easeOut` to `{ y = -20dp, scale = 1.4, blur = 12dp, alpha = 0 }`.
 */
@Composable
internal fun ExactLiquidGlassInputErrorHost(
    state: ExactGlassFieldState,
    modifier: Modifier = Modifier,
) {
    if (state.pills.isEmpty()) return
    val density = LocalDensity.current
    val topOffsetPx = with(density) { 4.dp.toPx().roundToInt() }

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                state.pills.forEach { pill ->
                    key(pill.id) {
                        ExactErrorPill(
                            message = pill.message,
                            leaving = pill.leaving,
                            onGone = { state.removePill(pill.id) },
                        )
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints.copy(minHeight = 0, maxHeight = Int.MAX_VALUE))
        // Zero layout height (relative h-0 anchor), pill paints floating at top = 4dp!
        layout(constraints.maxWidth, 0) {
            placeable.placeRelative(0, topOffsetPx, zIndex = 10f)
        }
    }
}

@Composable
private fun ExactErrorPill(
    message: String,
    leaving: Boolean,
    onGone: () -> Unit,
) {
    val dark = glassIsDark
    val animate = glassAnimationsEnabled()
    val density = LocalDensity.current

    var yDp by remember { mutableFloatStateOf(if (animate) ExactGlassInputMath.ERROR_FROM_Y_DP else 0f) }
    var scaleVal by remember { mutableFloatStateOf(if (animate) ExactGlassInputMath.ERROR_FROM_SCALE else 1f) }
    var blurDp by remember { mutableFloatStateOf(if (animate) ExactGlassInputMath.ERROR_FROM_BLUR_DP else 0f) }
    var alphaVal by remember { mutableFloatStateOf(if (animate) 0f else 1f) }

    // Enter: exact spring { bounce: 0.2, visualDuration: 0.2 }
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        val s = ExactSpringState(0f, 0f)
        val omega = ExactGlassInputMath.errorEnterOmega()
        val zeta = ExactGlassInputMath.errorEnterZeta()
        var lastNanos = withFrameNanos { it }
        while (!leaving) {
            val now = withFrameNanos { it }
            val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
            lastNanos = now
            val moving = stepExactSpring(s, 1f, omega, zeta, dt)
            val p = s.x
            yDp = ExactGlassInputMath.ERROR_FROM_Y_DP * (1f - p)
            scaleVal = ExactGlassInputMath.ERROR_FROM_SCALE + (1f - ExactGlassInputMath.ERROR_FROM_SCALE) * p
            blurDp = (ExactGlassInputMath.ERROR_FROM_BLUR_DP * (1f - p)).coerceAtLeast(0f)
            alphaVal = p.coerceIn(0f, 1f)
            if (!moving) break
        }
    }

    // Leave: 300ms easeOut to { y = -20dp, scale = 1.4, blur = 12dp, alpha = 0 } from current pose
    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        if (!animate) {
            onGone()
            return@LaunchedEffect
        }
        val startY = yDp
        val startScale = scaleVal
        val startBlur = blurDp
        val startAlpha = alphaVal
        val anim = Animatable(0f)
        anim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = ExactGlassInputMath.ERROR_LEAVE_MS,
                easing = ExactGlassInputMath.ERROR_LEAVE_EASING,
            ),
        ) {
            val k = value
            yDp = startY + (ExactGlassInputMath.ERROR_LEAVE_Y_DP - startY) * k
            scaleVal = startScale + (ExactGlassInputMath.ERROR_LEAVE_SCALE - startScale) * k
            blurDp = startBlur + (ExactGlassInputMath.ERROR_LEAVE_BLUR_DP - startBlur) * k
            alphaVal = startAlpha * (1f - k)
        }
        onGone()
    }

    val pillBg = if (dark) Color(0x29FF5C6C) else Color(0x1FCE2C3C)
    val pillText = if (dark) Color(0xFFFFA3AC) else Color(0xFFA12D39)
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurMod = if (supportsBlur && blurDp > 0.25f) {
        Modifier.blur(blurDp.dp)
    } else {
        Modifier
    }
    val compatScale = if (!supportsBlur && leaving) {
        1f + (scaleVal - 1f) * 0.55f
    } else {
        scaleVal
    }
    val compatAlpha = if (!supportsBlur && leaving) {
        val a = alphaVal.coerceIn(0f, 1f)
        a * a
    } else {
        alphaVal.coerceIn(0f, 1f)
    }

    Box(
        modifier = blurMod
            .graphicsLayer {
                translationY = with(density) { yDp.dp.toPx() }
                scaleX = compatScale
                scaleY = compatScale
                alpha = compatAlpha
            }
            .clip(CircleShape)
            .background(pillBg, CircleShape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            color = pillText,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.02.em,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 1:1 Android Compose + AGSL port of `GlassInput` from
 * https://liquidglass.onemorethink.dev/docs/input (`glass-input.tsx` + `engine.ts`):
 * - Frosted liquid glass capsule (`tint = 0.74`, `blur = 3.5dp`, `0.85dp` subtle hairline outline,
 *   vivid 2x optical saturation, soft flush drop shadow, `swell = false` — lights softly where tapped).
 * - When [clearable] is true and [value] is non-empty, a circular clear-button droplet pinches off
 *   the trailing end through an AGSL smooth-union (`melt`) gooey liquid bridge (`SPRINGS.dropletOut`:
 *   `omega = 5, zeta = 0.72`), revealing the `×` icon out of a 6dp blur (`delay 150ms`, `300ms`).
 * - Clicking the droplet clears the value, keeps focus on the field, and melts the droplet back in
 *   (`SPRINGS.dropletIn`: `omega = 13, zeta = 0.70`) without bulging the pill's end!
 */
@Composable
internal fun ExactLiquidGlassInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    size: ExactGlassInputSize = ExactGlassInputSize.MD,
    start: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
    clearable: Boolean = true,
    clearLabel: String = "Clear",
    material: LiquidGlassMaterial = LiquidGlassMaterial.CLEAR,
    tint: Float = 0.74f,
    blur: Dp = 3.5.dp,
    tintedColor: Color = Color.White,
    tintedContentColor: Color = Color(0xff171717),
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onClear: (() -> Unit)? = null,
) {
    val dark = glassIsDark
    val clear = material == LiquidGlassMaterial.CLEAR
    val resolvedTint = resolveGlassTint(tint)
    val surfaceColor = GlassCanvas
    val glassColor = if (clear) {
        if (surfaceColor.luminance() > 0.5f) Color.White else Color.Black
    } else {
        tintedColor
    }
    val fgColor = if (clear) {
        if (glassColor.luminance() > 0.5f) Color(0xff171717) else Color.White
    } else {
        tintedContentColor
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val animate = glassAnimationsEnabled()
    val vibrate = rememberGlassHaptic()
    val focusRequester = remember { FocusRequester() }

    val out = clearable && value.isNotEmpty() && enabled && !readOnly

    // Frame-stepped exact droplet spring (SPRINGS.dropletOut / SPRINGS.dropletIn + closing cap)
    val dropSpring = remember { ExactSpringState(if (out) 1f else 0f, 0f) }
    var dropVal by remember { mutableFloatStateOf(if (out) 1f else 0f) }
    var closingVal by remember { mutableFloatStateOf(if (out) 0f else 1f) }
    var dropSimJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(out, animate) {
        dropSimJob?.cancel()
        if (!animate) {
            dropSpring.x = if (out) 1f else 0f
            dropSpring.v = 0f
            dropVal = dropSpring.x
            closingVal = if (out) 0f else 1f
            return@LaunchedEffect
        }
        dropSimJob = launch {
            var lastNanos = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                lastNanos = now
                val target = if (out) 1f else 0f
                val omega = if (out) ExactGlassInputMath.DROPLET_OUT_OMEGA else ExactGlassInputMath.DROPLET_IN_OMEGA
                val zeta = if (out) ExactGlassInputMath.DROPLET_OUT_ZETA else ExactGlassInputMath.DROPLET_IN_ZETA
                val moving = stepExactSpring(dropSpring, target, omega, zeta, dt)
                closingVal = (closingVal + (if (out) -1f else 1f) * dt * 12f).coerceIn(0f, 1f)
                dropVal = dropSpring.x.coerceIn(0f, 1.06f)
                val closingDone = if (out) closingVal <= 0.001f else closingVal >= 0.999f
                if (!moving && closingDone) break
            }
        }
    }

    // Fingertip light on press (swell = false: glass stays completely still, only lights where touched!)
    val lightAnim = remember { Animatable(0f) }
    var touchAnchor by remember { mutableStateOf<Offset?>(null) }
    var lightJob by remember { mutableStateOf<Job?>(null) }

    // Trailing spacer pulls text back as the glass body retracts from the droplet (`duration-300`)
    val spacerTarget = if (out) size.height * ExactGlassInputMath.APART - size.padH * 0.5f else 0.dp
    val spacerWidth by animateDpAsState(
        targetValue = spacerTarget.coerceAtLeast(0.dp),
        animationSpec = if (animate) tween(300, easing = ExactGlassInputMath.DROPLET_EASING) else tween(0),
        label = "input-droplet-spacer",
    )

    // Cross icon enter (delay 150ms, 300ms) / exit (150ms): scale 0.4 <-> 1, opacity 0 <-> 0.7, blur 6dp <-> 0
    val crossProgress by animateFloatAsState(
        targetValue = if (out) 1f else 0f,
        animationSpec = when {
            !animate -> tween(0)
            out -> tween(durationMillis = 300, delayMillis = 150, easing = ExactGlassInputMath.DROPLET_EASING)
            else -> tween(durationMillis = 150, easing = ExactGlassInputMath.DROPLET_EASING)
        },
        label = "input-cross-reveal",
    )

    val backdrop = LocalGlassBackdrop.current
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (backdrop != null || !clear)
    val useCompatBackdrop = !useAgsl && backdrop != null && clear
    val shader = remember(useAgsl) { if (useAgsl) LiquidGlassInputDropletApi33.createShader() else null }
    val lensLayer = if (useAgsl || useCompatBackdrop) rememberGraphicsLayer() else null
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }

    val pressLightPointer = if (!enabled) Modifier else Modifier.pointerInput(animate) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            touchAnchor = down.position
            lightJob?.cancel()
            lightJob = scope.launch {
                if (animate) lightAnim.animateTo(1f, tween(90))
                else lightAnim.snapTo(1f)
            }
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id }
                if (ch == null || !ch.pressed) {
                    lightJob?.cancel()
                    lightJob = scope.launch {
                        if (animate) lightAnim.animateTo(0f, tween(420, easing = ExactGlassInputMath.DROPLET_EASING))
                        else lightAnim.snapTo(0f)
                    }
                    break
                }
            }
        }
    }

    Box(
        modifier = modifier
            .height(size.height)
            .graphicsLayer { alpha = if (enabled) 1f else 0.40f }
            .then(pressLightPointer)
            .onGloballyPositioned { coordinates.value = it }
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                if (w <= 2f || h <= 2f) return@drawWithCache onDrawBehind {}
                // Generous shadow bleed padding matching OPTICS.shadowSoftness = 4.17 & shadowOffset = 1.82
                val padX = ceil(max(18.dp.toPx(), h * 0.65f))
                val padTop = ceil(max(14.dp.toPx(), h * 0.45f))
                val padBottom = ceil(max(28.dp.toPx(), h * 1.15f))
                val canvasW = ceil(w + padX * 2f).toInt().coerceAtLeast(4)
                val canvasH = ceil(h + padTop + padBottom).toInt().coerceAtLeast(4)
                val blurPx = blur.toPx().coerceAtLeast(0f)
                val densityPx = density.density

                onDrawBehind {
                    val t = if (clearable) dropVal.coerceIn(0f, 1.06f) else 0f
                    val pullPx = h * ExactGlassInputMath.APART * t
                    val bridgePx = if (t > 0.001f) {
                        ExactGlassInputMath.dropletBridgePx(h, pullPx, t, closingVal)
                    } else 0f
                    val anchor = touchAnchor ?: Offset(w * 0.5f, h * 0.5f)
                    val lightVal = lightAnim.value.coerceIn(0f, 1f)
                    var drewAgsl = false

                    if (useAgsl && shader != null && lensLayer != null) {
                        val src = backdrop?.coordinates?.value
                        val dst = coordinates.value
                        val canSample = clear && src != null && dst != null &&
                            src.isAttached && dst.isAttached &&
                            src.findRootCoordinates() === dst.findRootCoordinates()

                        if (canSample) {
                            val originInSrc = src.localPositionOf(dst, Offset.Zero)
                            val endInSrc = src.localPositionOf(dst, Offset(w, h))
                            val sx = (endInSrc.x - originInSrc.x) / w
                            val sy = (endInSrc.y - originInSrc.y) / h
                            if (sx.isFinite() && sy.isFinite() && sx > 0f && sy > 0f) {
                                val eff = LiquidGlassInputDropletApi33.createEffect(
                                    shader = shader,
                                    canvasW = canvasW.toFloat(),
                                    canvasH = canvasH.toFloat(),
                                    centerX = padX + w * 0.5f,
                                    centerY = padTop + h * 0.5f,
                                    hostW = w,
                                    hostH = h,
                                    pullPx = pullPx,
                                    dropletVisible = t > 0.001f,
                                    bridgePx = bridgePx,
                                    devicePx = densityPx,
                                    clear = true,
                                    frostCover = resolvedTint,
                                    surface = surfaceColor,
                                    color = glassColor,
                                    anchorX = padX + anchor.x,
                                    anchorY = padTop + anchor.y,
                                    lightStrength = lightVal * (if (dark) 0.22f else 0.34f),
                                    dark = dark,
                                    blurPx = blurPx,
                                )
                                if (eff != null) {
                                    lensLayer.renderEffect = eff
                                    lensLayer.record(IntSize(canvasW, canvasH)) {
                                        drawRect(surfaceColor)
                                        translate(padX, padTop) {
                                            scale(1f / sx, 1f / sy, Offset.Zero) {
                                                translate(-originInSrc.x, -originInSrc.y) {
                                                    drawLayer(backdrop.layer)
                                                }
                                            }
                                        }
                                    }
                                    translate(-padX, -padTop) { drawLayer(lensLayer) }
                                    drewAgsl = true
                                }
                            }
                        } else if (!clear) {
                            val eff = LiquidGlassInputDropletApi33.createEffect(
                                shader = shader,
                                canvasW = canvasW.toFloat(),
                                canvasH = canvasH.toFloat(),
                                centerX = padX + w * 0.5f,
                                centerY = padTop + h * 0.5f,
                                hostW = w,
                                hostH = h,
                                pullPx = pullPx,
                                dropletVisible = t > 0.001f,
                                bridgePx = bridgePx,
                                devicePx = densityPx,
                                clear = false,
                                frostCover = 0f,
                                surface = surfaceColor,
                                color = glassColor,
                                anchorX = padX + anchor.x,
                                anchorY = padTop + anchor.y,
                                lightStrength = lightVal * (if (dark) 0.22f else 0.34f),
                                dark = dark,
                                blurPx = 0f,
                            )
                            if (eff != null) {
                                lensLayer.renderEffect = eff
                                lensLayer.record(IntSize(canvasW, canvasH)) {
                                    drawRect(surfaceColor)
                                }
                                translate(-padX, -padTop) { drawLayer(lensLayer) }
                                drewAgsl = true
                            }
                        }
                    }

                    // High-craft API 26–32 / no-backdrop fallback with real gooey Bezier droplet bridge
                    if (!drewAgsl) {
                        val gooeyPath = LiquidGlassGooeyPathCompat.buildPath(
                            hostW = w,
                            hostH = h,
                            pullPx = pullPx,
                            bridgePx = bridgePx,
                            dropletVisible = t > 0.001f,
                        )
                        val hasLiveBackdrop = if (useCompatBackdrop) {
                            drawCompatOpticalPathBackdrop(
                                backdrop = backdrop,
                                lensLayer = lensLayer,
                                targetCoords = coordinates.value,
                                surfaceColor = surfaceColor,
                                path = gooeyPath,
                                width = w,
                                height = h,
                                blurPx = blurPx,
                                centerMag = 1.04f,
                            )
                        } else false
                        drawCompatLiquidGlassPath(
                            path = gooeyPath,
                            width = w,
                            height = h,
                            clear = clear,
                            tintColor = glassColor,
                            frostCover = resolvedTint,
                            dark = dark,
                            hasLiveBackdrop = hasLiveBackdrop,
                            anchor = anchor,
                            lightStrength = lightVal,
                        )
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Content row: [start] [BasicTextField] [end] [retracting spacer]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(size.height)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = enabled,
                    onClick = { focusRequester.requestFocus() },
                )
                .padding(horizontal = size.padH),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (start != null) {
                Box(Modifier.graphicsLayer { alpha = 0.60f }, contentAlignment = Alignment.Center) {
                    start()
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        color = fgColor.copy(alpha = 0.50f),
                        fontSize = size.textSizeSp.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    enabled = enabled,
                    readOnly = readOnly,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = fgColor,
                        fontSize = size.textSizeSp.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(fgColor),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions,
                    visualTransformation = visualTransformation,
                )
            }
            if (end != null) {
                Box(Modifier.graphicsLayer { alpha = 0.60f }, contentAlignment = Alignment.Center) {
                    end()
                }
            }
            if (clearable && spacerWidth > 0.dp) {
                Spacer(Modifier.width((spacerWidth - 8.dp).coerceAtLeast(0.dp)))
            }
        }

        // Trailing clear-button droplet (`data-glass-drop`)
        if (clearable) {
            val crossScale = 0.4f + 0.6f * crossProgress
            val crossAlpha = 0.70f * crossProgress
            val crossBlurDp = ((1f - crossProgress) * 6f).dp
            val crossBlurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && crossBlurDp.value > 0.25f) {
                Modifier.blur(crossBlurDp)
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(size.height)
                    .clip(CircleShape)
                    .then(
                        if (out) {
                            Modifier
                                .semantics {
                                    role = Role.Button
                                    contentDescription = clearLabel
                                }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        vibrate()
                                        onValueChange("")
                                        onClear?.invoke()
                                        focusRequester.requestFocus()
                                    },
                                )
                        } else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (crossProgress > 0.01f) {
                    Image(
                        painter = painterResource(R.drawable.ui_close),
                        contentDescription = null,
                        modifier = crossBlurMod
                            .size(size.iconSize)
                            .graphicsLayer {
                                scaleX = crossScale
                                scaleY = crossScale
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                    rotationZ = -45f * (1f - crossProgress)
                                }
                                alpha = crossAlpha
                            },
                        colorFilter = ColorFilter.tint(fgColor),
                    )
                }
            }
        }
    }
}

/**
 * 1:1 AGSL port of `engine.ts` `bodyShape()` (pill + polynomial smooth-union `melt` droplet)
 * combined with `glass-input.tsx`'s exact `OPTICS`:
 * - outline: `#000000` @ 0.13 alpha (or crisp white 0.16 in dark), `0.85px` width
 * - inner = 0.25, reflection = 0.25, caustic = 0.25, rim = 0.75, saturation = 2.0
 * - shadow = 1.74, shadowSoftness = 4.17, shadowOffset = 1.82, shadowFlush = true
 * - blur = 3.5dp chained before optical refraction + frost mix (`tint = 0.74`)
 */
@Keep
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object LiquidGlassInputDropletApi33 {
    private const val SHADER = """
        uniform shader backdrop;
        uniform float2 uSize;
        uniform float2 uCenter;      // in design units
        uniform float2 uHalf;        // body half-size in design units (shrinks as droplet pulls back)
        uniform float uBodyX;        // body x-shift in design units (-pull/2)
        uniform float3 uDrop;        // (dropCenterX, dropRadius, bridgeK) in design units
        uniform float uUnit;         // hostH / 120.0
        uniform float uDevicePx;     // 1 physical px in design units
        uniform float uRadius;       // corner radius in design units
        uniform float uTextured;     // 1.0 = clear frosted glass, 0.0 = tinted solid-core
        uniform float uFrost;        // frost cover (0.74 default)
        uniform float3 uSurface;     // page surface rgb
        uniform float3 uFrostCenter; // glass tint color
        uniform float4 uLight;       // (localX, localY, radius, whiteStrength) fingertip light
        uniform float4 uOutline;     // (r, g, b, alpha)
        uniform float uOutlineW;     // outline width in design units (0.85dp)
        uniform float uDark;

        float roundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float dim1(float k) {
            return pow(clamp(k, 0.0, 1.0), 0.45454545);
        }

        float3 dim3(float3 k) {
            return pow(clamp(k, float3(0.0), float3(1.0)), float3(0.45454545));
        }

        // Exact bodyShape() from engine.ts lines 1025-1032: pill smoothly unioned with droplet
        float bodyShape(float2 p) {
            float body = roundRect(p - float2(uBodyX, 0.0), uHalf, uRadius);
            if (uDrop.y > 0.0) {
                float d = length(p - float2(uDrop.x, 0.0)) - uDrop.y;
                float k = max(uDrop.z, 1e-3);
                float h = clamp(0.5 + 0.5 * (d - body) / k, 0.0, 1.0);
                body = mix(d, body, h) - k * h * (1.0 - h);
            }
            return body;
        }

        float heightAt(float2 p, float bevel) {
            float d = bodyShape(p);
            float t = pow(clamp(-d / max(bevel, 1.0), 0.0, 1.0), 0.71428571);
            return sqrt(max(1.0 - (1.0 - t) * (1.0 - t), 0.0));
        }

        float3 sampleBackdrop(float2 dPos) {
            float2 px = clamp(dPos * uUnit, float2(0.5), uSize - float2(0.5));
            half4 c = backdrop.eval(px);
            return float3(c.r, c.g, c.b) + (1.0 - float(c.a)) * uSurface;
        }

        half4 main(float2 fragCoord) {
            float2 local = fragCoord / uUnit - uCenter;
            float dist = bodyShape(local);
            float ny = local.y / max(uHalf.y, 1.0);
            float nx = local.x / max(uHalf.x + abs(uBodyX), 1.0);

            // 1. Flush soft two-layer outside shadow matching OPTICS (shadow=1.74, soft=4.17, offset=1.82, flush=true)
            float shBase = 0.12 * 0.55 * 1.74 * (uDark > 0.5 ? 1.55 : 1.0);
            float shSoft = 34.0 * 0.60 * 2.15;
            float shOff = 22.0 * 0.50 * 1.82;
            float vFade = smoothstep(-0.25, 0.85, ny) * 0.86 + 0.14;
            float outside = smoothstep(-2.0, 10.0, dist);
            float nearS = 1.0 - smoothstep(-4.0, shSoft, bodyShape(local - float2(0.0, shOff * 0.55)));
            float farS = 1.0 - smoothstep(-8.0, shSoft * 1.5, bodyShape(local - float2(0.0, shOff)));
            float borderPx = min(min(fragCoord.x, fragCoord.y), min(uSize.x - fragCoord.x, uSize.y - fragCoord.y));
            float sh = clamp((nearS * 0.60 + farS * 0.45) * shBase * vFade * outside, 0.0, 0.58) * smoothstep(0.0, 14.0, borderPx);
            float shA = 1.0 - dim1(1.0 - sh);
            float4 outsideCol = float4(0.0, 0.0, 0.0, shA);

            float aa = max(uDevicePx * 0.85, 0.25);
            float mask = 1.0 - smoothstep(-aa, aa, dist);
            if (mask <= 0.001) {
                return half4(outsideCol);
            }

            // 2. Bevel height field & SDF gradient across unified body + droplet silhouette
            float bevel = 50.4;
            float e = 1.25;
            float h = heightAt(local, bevel);
            float2 grad = float2(heightAt(local + float2(e, 0.0), bevel) - h, heightAt(local + float2(0.0, e), bevel) - h) / e;
            float3 normal = normalize(float3(-grad * 42.0, 1.0));
            float depth = clamp(1.0 - h, 0.0, 1.0);
            float edge = 1.0 - smoothstep(0.0, bevel * 0.35, -dist);
            float2 dGrad = float2(
                bodyShape(local + float2(e, 0.0)) - dist,
                bodyShape(local + float2(0.0, e)) - dist
            );
            float dLen = length(dGrad);
            float2 dir = dLen > 1e-4 ? dGrad / dLen : float2(0.0, -1.0);

            // 3. Refraction + chromatic dispersion + OPTICS.saturation = 2.0
            float3 glass;
            if (uTextured > 0.5) {
                float2 bend = -dir * 44.0 * pow(max(edge, 1e-4), 1.6);
                float split = 0.12 * 0.35;
                float2 at = uCenter + local;
                float rCh = sampleBackdrop(at + bend * (1.0 + split)).r;
                float gCh = sampleBackdrop(at + bend).g;
                float bCh = sampleBackdrop(at + bend * (1.0 - split)).b;
                glass = float3(rCh, gCh, bCh);
                float luma = dot(glass, float3(0.2126, 0.7152, 0.0722));
                glass = clamp(mix(float3(luma), glass, 2.0), 0.0, 1.0);
            } else {
                glass = mix(uSurface, uFrostCenter, 1.0 - edge * 0.14);
            }

            // 4. Quarter-strength top absorption (OPTICS.reflection = 0.25)
            float top = (1.0 - smoothstep(-0.05, 0.75, ny)) * (1.0 - nx * 0.12) * 0.30 * 0.60 * 0.25 + 0.005;
            glass *= dim3(float3(1.0) - float3(1.0, 1.0, 0.72) * top);

            // 5. Frosted tint (0.74 default; slightly clearer along optical bevel edgeClear = 0.20)
            float edgeFade = mix(1.0, 0.80, pow(max(depth, 1e-4), 1.5));
            glass = mix(glass, uFrostCenter, clamp(uFrost * edgeFade * uTextured, 0.0, 0.94));

            // 6. Quarter-strength inner bevel shading (OPTICS.inner = 0.25)
            float up = clamp(-dir.y, 0.0, 1.0);
            float right = clamp(dir.x, 0.0, 1.0);
            float left = clamp(-dir.x, 0.0, 1.0);
            float down = clamp(dir.y, 0.0, 1.0);
            float inner = 0.10 * 0.25;
            float innerBand = smoothstep(bevel * -0.19, bevel * -0.024, dist);
            glass *= dim1(1.0 - innerBand * (up + left * 0.6 + right * 0.3 + down * 0.15) * inner * 2.2);
            float deepBand = smoothstep(bevel * -0.73, bevel * -0.13, dist);
            glass *= dim1(1.0 - deepBand * left * inner * 2.0);

            // 7. Studio Fresnel rim light (OPTICS.rim = 0.75) flowing smoothly across body + liquid neck + droplet!
            float fresnel = pow(clamp(1.0 - normal.z, 0.0, 1.0), 6.0);
            float rimW = max(uDevicePx * 1.1, 1.0);
            float rimLine = 1.0 - smoothstep(0.0, rimW * 1.6, abs(dist + rimW * 1.6));
            float fall = exp(-(local.y / 30.0) * (local.y / 30.0));
            float studio = right * right * fall * 0.85 + down * down * 0.22 + left * left * 0.55 + up * up * 0.45;
            float3 rimCol = mix(
                float3(1.0),
                mix(float3(0.84, 0.92, 1.08), float3(1.16, 0.95, 0.80), smoothstep(0.1, -0.5, nx)),
                down * 0.5
            );
            glass += rimCol * (rimLine * studio * 0.55 * 0.75 + fresnel * 0.025);

            // 8. Fingertip press white light (LIGHT) where tapped
            if (uLight.w > 0.002) {
                float white = uLight.w * max(1.0 - length(local - uLight.xy) / max(uLight.z, 1.0), 0.0);
                glass = mix(glass, float3(1.0), min(white, 1.0));
            }

            // 9. Quarter-strength warm bottom caustic (OPTICS.caustic = 0.25)
            glass += float3(1.0, 0.92, 0.86) * smoothstep(0.72, 0.98, depth) * down * (0.08 * 0.25);

            // 10. Exact OPTICS hairline outline at the very edge (0.85dp @ 13% black light / 16% white dark)
            if (uOutlineW > 0.0) {
                float outlineMask = smoothstep(-uOutlineW - aa, -uOutlineW + aa, dist);
                glass = mix(glass, uOutline.rgb, outlineMask * uOutline.a);
            }

            float4 glassCol = float4(clamp(glass, float3(0.0), float3(1.0)), 1.0);
            float4 outCol = mix(outsideCol, glassCol, mask);
            return half4(outCol);
        }
    """

    fun createShader(): RuntimeShader? = runCatching { RuntimeShader(SHADER) }.getOrNull()

    fun createEffect(
        shader: RuntimeShader,
        canvasW: Float,
        canvasH: Float,
        centerX: Float,
        centerY: Float,
        hostW: Float,
        hostH: Float,
        pullPx: Float,
        dropletVisible: Boolean,
        bridgePx: Float,
        devicePx: Float,
        clear: Boolean,
        frostCover: Float,
        surface: Color,
        color: Color,
        anchorX: Float,
        anchorY: Float,
        lightStrength: Float,
        dark: Boolean,
        blurPx: Float,
    ) = runCatching {
        val hPx = max(hostH, 2f)
        val unit = hPx / 120f
        val dPx = 1f / max(unit, 1e-3f)
        val bodyHalfW = ((hostW - pullPx) * 0.5f).coerceAtLeast(hPx * 0.5f)
        val bodyHalfH = hPx * 0.5f
        val bodyShiftX = -pullPx * 0.5f
        val dropCenterX = (hostW - hPx) * 0.5f
        val dropRadius = if (dropletVisible) hPx * 0.5f else 0f

        val localAnchorX = (anchorX - centerX) / unit
        val localAnchorY = (anchorY - centerY) / unit
        val lightRadiusPx = (max(hostW, hPx) * 0.72f).coerceIn(36f * devicePx, 170f * devicePx)

        // OPTICS: #000000 @ 0.13 in light, crisp #FFFFFF @ 0.16 in dark, width 0.85dp
        val outlineRgb = if (dark) floatArrayOf(1f, 1f, 1f, 0.16f) else floatArrayOf(0f, 0f, 0f, 0.13f)
        val outlineWPx = 0.85f * devicePx

        shader.setFloatUniform("uSize", canvasW, canvasH)
        shader.setFloatUniform("uCenter", centerX / unit, centerY / unit)
        shader.setFloatUniform("uHalf", bodyHalfW / unit, bodyHalfH / unit)
        shader.setFloatUniform("uBodyX", bodyShiftX / unit)
        shader.setFloatUniform("uDrop", dropCenterX / unit, dropRadius / unit, bridgePx / unit)
        shader.setFloatUniform("uUnit", unit)
        shader.setFloatUniform("uDevicePx", dPx)
        shader.setFloatUniform("uRadius", bodyHalfH / unit)
        shader.setFloatUniform("uTextured", if (clear) 1f else 0f)
        shader.setFloatUniform("uFrost", frostCover)
        shader.setFloatUniform("uSurface", surface.red, surface.green, surface.blue)
        shader.setFloatUniform("uFrostCenter", color.red, color.green, color.blue)
        shader.setFloatUniform("uLight", localAnchorX, localAnchorY, lightRadiusPx / unit, lightStrength)
        shader.setFloatUniform("uOutline", outlineRgb[0], outlineRgb[1], outlineRgb[2], outlineRgb[3])
        shader.setFloatUniform("uOutlineW", outlineWPx / unit)
        shader.setFloatUniform("uDark", if (dark) 1f else 0f)

        val refractEffect = RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
        // Chain frosted Gaussian blur BEFORE optical refraction (exact 3.5px frost from glass-input.tsx!)
        val combined = if (clear && blurPx > 0.6f) {
            val blurEff = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            RenderEffect.createChainEffect(refractEffect, blurEff)
        } else {
            refractEffect
        }
        combined.asComposeRenderEffect()
    }.getOrNull()
}
