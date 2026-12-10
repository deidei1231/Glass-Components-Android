package com.glasscomponents.android.glass

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =================================================================================================
// Exact GlassTempo, GlassSwap, GlassReveal, GlassButtonGroup, and GlassMenu (opening: 'grow')
// 1:1 Android Compose + AGSL port of:
//   - https://liquidglass.onemorethink.dev/docs/button-group (glass-button-group.tsx)
//   - glass-layer.tsx (GlassSwap, GlassReveal, GLASS_REVEAL, TEMPO_CSS, TOUCH_HOLD)
//   - glass-menu.tsx + glass-popup.tsx + engine.ts (MENU grow morph constants)
// =================================================================================================

internal enum class ExactGlassTempo(
    val swapMs: Int,
    val swapEasing: Easing,
    val letterMs: Int,
    val letterEasing: Easing,
    val menuOpenPeriod: Float,
    val menuClosePeriod: Float,
) {
    DEFAULT(
        swapMs = 340,
        swapEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f),
        letterMs = 360,
        letterEasing = EaseOut,
        menuOpenPeriod = 0.36f,
        menuClosePeriod = 0.26f,
    ),
    QUICK(
        swapMs = 220,
        swapEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f),
        letterMs = 220,
        letterEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f),
        menuOpenPeriod = 0.24f,
        menuClosePeriod = 0.18f,
    ),
}

internal val LocalExactGlassTempo = compositionLocalOf { ExactGlassTempo.DEFAULT }

/** Exact timing from glass-layer.tsx: GLASS_REVEAL = 320ms cubic-bezier(0.4, 0, 0.6, 1). */
internal val ExactGlassRevealEasing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)
internal const val EXACT_GLASS_REVEAL_MS = 320
/** How long a word a finger brought stays after the finger has lifted (ms). */
internal const val EXACT_GLASS_TOUCH_HOLD_MS = 1200L

private val ExactGroupLightRiseSpring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.62f, stiffness = 360f)
private val ExactGroupFadeEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Exact size scale from glass-button-group.tsx (`bodies`, `items`, `pads`, `gaps`, `rules`). */
internal enum class ExactGlassButtonGroupSize(
    val itemHeight: Dp,
    val bodyPadding: Dp,
    val stackedRadius: Dp,
    val itemPadH: Dp,
    val gap: Dp,
    val fontSizeSp: Float,
    val iconSize: Dp,
    val separatorHeight: Dp,
) {
    SM(28.dp, 2.dp, 16.dp, 12.dp, 6.dp, 13f, 14.dp, 14.dp),
    MD(32.dp, 4.dp, 20.dp, 14.dp, 8.dp, 14f, 16.dp, 16.dp),
    LG(40.dp, 4.dp, 24.dp, 18.dp, 8.dp, 15f, 18.dp, 20.dp),
}

internal enum class ExactGlassButtonGroupOrientation {
    HORIZONTAL,
    VERTICAL,
}

@Immutable
private data class ExactButtonGroupScopeState(
    val size: ExactGlassButtonGroupSize,
    val vertical: Boolean,
    val contentColor: Color,
    val enabled: Boolean,
)

private val LocalExactButtonGroup = compositionLocalOf {
    ExactButtonGroupScopeState(
        size = ExactGlassButtonGroupSize.MD,
        vertical = false,
        contentColor = Color(0xff171717),
        enabled = true,
    )
}

/**
 * Exact 1:1 port of `GlassSwap` (glass-layer.tsx lines 299–381):
 * - First render shows immediately with zero animation.
 * - Whenever [text] changes, each character animates in staggered by 10ms (`--glass-c * 0.01s`)
 *   out of a soft blur (10dp -> 0dp on API 31+) and brightness 0 -> 1 over 400ms (250ms in QUICK).
 */
@Composable
internal fun ExactLiquidGlassSwapText(
    text: String,
    color: Color,
    fontSizeSp: Float,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.SemiBold,
    tempo: ExactGlassTempo = LocalExactGlassTempo.current,
) {
    val animate = glassAnimationsEnabled()
    var lastText by remember { mutableStateOf(text) }
    var turn by remember { mutableIntStateOf(0) }
    if (text != lastText) {
        lastText = text
        turn++
    }
    if (turn == 0 || !animate) {
        Text(
            text = text,
            color = color,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 4f).sp,
            fontWeight = fontWeight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }
    key(turn) {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            text.forEachIndexed { idx, ch ->
                val progress = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    if (idx > 0) delay(idx * 10L)
                    progress.animateTo(1f, tween(durationMillis = tempo.letterMs, easing = tempo.letterEasing))
                }
                val p = progress.value.coerceIn(0f, 1f)
                val blurDp = ((1f - p) * 10f).dp
                val charColor = lerp(Color.Black, color, p)
                val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp.value > 0.25f) {
                    Modifier.blur(blurDp)
                } else {
                    Modifier
                }
                Text(
                    text = ch.toString(),
                    color = charColor,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp + 4f).sp,
                    fontWeight = fontWeight,
                    maxLines = 1,
                    modifier = blurMod.graphicsLayer { alpha = p },
                )
            }
        }
    }
}

/**
 * Outer layout-only toolbar container matching nested `<GlassButtonGroup>` (`gap-2` = 8dp)
 * so some actions share one glass body and others sit apart in their own glass bodies.
 */
@Composable
internal fun ExactLiquidGlassButtonGroupRow(
    modifier: Modifier = Modifier,
    tempo: ExactGlassTempo = LocalExactGlassTempo.current,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    content: @Composable RowScope.() -> Unit,
) {
    CompositionLocalProvider(LocalExactGlassTempo provides tempo) {
        Row(
            modifier = modifier,
            horizontalArrangement = horizontalArrangement,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * Related actions in ONE shared body of Liquid Glass (`GlassButtonGroup`).
 * - Default `material = TINTED` is white (`#FFFFFF` / `#171717` text) on both light and dark themes
 *   unless overridden via [tintedColor] / [tintedContentColor] (exact `WHITE` rule in glass-button-group.tsx).
 * - `material = CLEAR` refracts the live backdrop through `LiquidGlassExactLensApi33` with [tint].
 * - Pressing ANY item swells the whole glass body (out-of-phase X/Y wobble, clamped scale up to 1.08x),
 *   lights the glass at the exact fingertip coordinates, and follows elastic gel-pull (`PULL`).
 */
@Composable
internal fun ExactLiquidGlassButtonGroup(
    modifier: Modifier = Modifier,
    orientation: ExactGlassButtonGroupOrientation = ExactGlassButtonGroupOrientation.HORIZONTAL,
    size: ExactGlassButtonGroupSize = ExactGlassButtonGroupSize.MD,
    material: LiquidGlassMaterial = LiquidGlassMaterial.TINTED,
    tint: Float = 0f,
    tintedColor: Color = Color.White,
    tintedContentColor: Color = Color(0xff171717),
    cornerRadius: Dp? = null,
    pull: Boolean = true,
    disabled: Boolean = false,
    tempo: ExactGlassTempo = LocalExactGlassTempo.current,
    content: @Composable () -> Unit,
) {
    val vertical = orientation == ExactGlassButtonGroupOrientation.VERTICAL
    val dark = glassIsDark
    val clear = material == LiquidGlassMaterial.CLEAR
    val resolvedTint = resolveGlassTint(tint)
    val enabled = !disabled
    val surfaceColor = GlassCanvas
    val disabledGlassColor = if (dark) Color(0xff3a3b40) else Color(0xffd2d3d7)

    val glassColor = when {
        !enabled -> disabledGlassColor
        clear -> if (surfaceColor.luminance() > 0.5f) Color.White else Color.Black
        else -> tintedColor
    }
    val fgColor = when {
        !enabled -> if (dark) Color(0xff8e8e93) else Color(0xff75757b)
        clear -> if (glassColor.luminance() > 0.5f) Color(0xff171717) else Color.White
        else -> tintedContentColor
    }

    val scope = rememberCoroutineScope()
    val animate = glassAnimationsEnabled()
    val density = LocalDensity.current

    val pressAnim = remember { Animatable(0f) }
    val growXAnim = remember { Animatable(0f) }
    val growYAnim = remember { Animatable(0f) }
    val scaleAnim = remember { Animatable(1f) }
    val glowAmountAnim = remember { Animatable(0f) }
    val glowSpreadAnim = remember { Animatable(0f) }
    val lightAnim = remember { Animatable(0f) }
    val pullXAnim = remember { Animatable(0f) }
    val pullYAnim = remember { Animatable(0f) }
    var touchLocal by remember { mutableStateOf<Offset?>(null) }
    var lightAnchor by remember { mutableStateOf<Offset?>(null) }
    var releaseJob by remember { mutableStateOf<Job?>(null) }
    var glowJob by remember { mutableStateOf<Job?>(null) }
    var downAtMs by remember { mutableStateOf(0L) }
    var hostSizePx by remember { mutableStateOf(IntSize.Zero) }

    fun targetPressScale(): Float {
        val w = hostSizePx.width.toFloat().coerceAtLeast(32f)
        val h = hostSizePx.height.toFloat().coerceAtLeast(32f)
        val maxGrowPx = with(density) { 6.dp.toPx() }
        val maxSide = max(w, h)
        val capped = 1f + (2f * maxGrowPx) / maxSide
        return min(1.08f, max(1.025f, capped))
    }

    fun triggerDown(pos: Offset) {
        releaseJob?.cancel()
        glowJob?.cancel()
        downAtMs = android.os.SystemClock.uptimeMillis()
        touchLocal = pos
        lightAnchor = pos
        val sTarget = targetPressScale()
        if (!animate) {
            scope.launch {
                pressAnim.snapTo(1f)
                scaleAnim.snapTo(sTarget)
                glowAmountAnim.snapTo(1f)
                lightAnim.snapTo(1f)
            }
            return
        }
        scope.launch { pressAnim.animateTo(1f, ExactPressSpring) }
        scope.launch { growXAnim.animateTo(1f, ExactHoverXSpring) }
        scope.launch { growYAnim.animateTo(1f, ExactHoverYSpring) }
        scope.launch { scaleAnim.animateTo(sTarget, ExactPressSpring) }
        scope.launch { lightAnim.animateTo(1f, ExactGroupLightRiseSpring) }
        glowJob = scope.launch {
            glowSpreadAnim.snapTo(0f)
            glowAmountAnim.animateTo(1f, tween(85, easing = ExactGroupFadeEasing))
        }
    }

    fun triggerRelease() {
        val elapsed = android.os.SystemClock.uptimeMillis() - downAtMs
        val minSwellRemain = (135L - elapsed).coerceAtLeast(0L)
        val minGlowRemain = (190L - elapsed).coerceAtLeast(0L)
        releaseJob?.cancel()
        releaseJob = scope.launch {
            if (animate) {
                launch { pullXAnim.animateTo(0f, ExactPullReleaseSpring) }
                launch { pullYAnim.animateTo(0f, ExactPullReleaseSpring) }
                if (minSwellRemain > 0L) delay(minSwellRemain)
                launch { pressAnim.animateTo(0f, ExactPressSpring) }
                launch { growXAnim.animateTo(0f, ExactHoverXSpring) }
                launch { growYAnim.animateTo(0f, ExactHoverYSpring) }
                launch { scaleAnim.animateTo(1f, ExactPressSpring) }
                launch { lightAnim.animateTo(0f, tween(420, easing = ExactGroupFadeEasing)) }
            } else {
                pullXAnim.snapTo(0f)
                pullYAnim.snapTo(0f)
                pressAnim.snapTo(0f)
                growXAnim.snapTo(0f)
                growYAnim.snapTo(0f)
                scaleAnim.snapTo(1f)
                lightAnim.snapTo(0f)
            }
        }
        glowJob?.cancel()
        glowJob = scope.launch {
            if (!animate) {
                glowAmountAnim.snapTo(0f)
                glowSpreadAnim.snapTo(0f)
                return@launch
            }
            if (glowAmountAnim.value < 0.85f) {
                glowAmountAnim.animateTo(1f, tween(60))
            }
            if (minGlowRemain > 0L) delay(minGlowRemain)
            launch { glowSpreadAnim.animateTo(1f, tween(480, easing = ExactGroupFadeEasing)) }
            glowAmountAnim.animateTo(0f, tween(480, easing = ExactGroupFadeEasing))
        }
    }

    val backdrop = LocalGlassBackdrop.current
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (backdrop != null || !clear || !enabled)
    val shader = remember(useAgsl) { if (useAgsl) LiquidGlassExactLensApi33.createShader() else null }
    val lensLayer = if (useAgsl) rememberGraphicsLayer() else null
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }

    val resolvedRadius = cornerRadius ?: if (vertical) size.stackedRadius else null
    val shape = if (resolvedRadius == null) CircleShape else RoundedCornerShape(resolvedRadius)
    val oneRowHeightDp = size.itemHeight + size.bodyPadding * 2

    // Observe pointer on Initial pass so child items still handle clicks cleanly!
    val groupPointer = Modifier.pointerInput(pull, animate) {
        val scrollHandOff = 44.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val start = down.position
            val maxSide = max(this.size.width.toFloat(), this.size.height.toFloat())
            val smallUntilPx = 72.dp.toPx()
            val reachPx = if (maxSide <= smallUntilPx) {
                4.dp.toPx() + 0.15f * maxSide
            } else {
                min(10.dp.toPx(), 3.dp.toPx() + 0.04f * maxSide)
            }
            triggerDown(start)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    triggerRelease()
                    break
                }
                touchLocal = change.position
                if (pull && animate) {
                    val dx = change.position.x - start.x
                    val dy = change.position.y - start.y
                    if (abs(dy) > scrollHandOff && abs(dy) > abs(dx) * 1.6f) {
                        triggerRelease()
                        break
                    }
                    val tx = (tanh((dx * 0.55f / max(reachPx, 1f)).toDouble()) * reachPx).toFloat()
                    val ty = (tanh((dy * 0.55f / max(reachPx, 1f)).toDouble()) * reachPx).toFloat()
                    scope.launch {
                        pullXAnim.snapTo(tx)
                        pullYAnim.snapTo(ty)
                    }
                }
            }
        }
    }

    val scopeState = remember(size, vertical, fgColor, enabled) {
        ExactButtonGroupScopeState(size = size, vertical = vertical, contentColor = fgColor, enabled = enabled)
    }

    CompositionLocalProvider(
        LocalExactButtonGroup provides scopeState,
        LocalExactGlassTempo provides tempo,
    ) {
        Box(
            modifier = modifier
                .then(groupPointer)
                .graphicsLayer {
                    val s = scaleAnim.value
                    val pxVal = pullXAnim.value
                    val pyVal = pullYAnim.value
                    val maxSide = max(this.size.width, this.size.height).coerceAtLeast(32f)
                    val isSmall = maxSide <= with(density) { 72.dp.toPx() }
                    val stretchMax = if (isSmall) 0.20f else 0.12f
                    val pNormX = (abs(pxVal) / max(this.size.width, 40f)).coerceIn(0f, 1f)
                    val pNormY = (abs(pyVal) / max(this.size.height, 32f)).coerceIn(0f, 1f)
                    val rawSx = 1f + (pNormX * 0.5f).coerceAtMost(stretchMax)
                    val rawSy = 1f + (pNormY * 0.5f).coerceAtMost(stretchMax)
                    val stretchX = (rawSx / sqrt(rawSy)).coerceIn(0.88f, 1.20f)
                    val stretchY = (rawSy / sqrt(rawSx)).coerceIn(0.88f, 1.20f)
                    val wobbleX = 1f + (growXAnim.value - pressAnim.value) * 0.04f
                    val wobbleY = 1f + (growYAnim.value - pressAnim.value) * 0.05f
                    scaleX = s * stretchX * wobbleX
                    scaleY = s * stretchY * wobbleY
                    translationX = pxVal
                    translationY = pyVal
                }
                .onGloballyPositioned {
                    coordinates.value = it
                    hostSizePx = it.size
                }
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height
                    if (w <= 2f || h <= 2f) return@drawWithCache onDrawBehind {}
                    val rowH = oneRowHeightDp.toPx()
                    val refH = if (vertical) rowH else h
                    val padX = ceil(max(12.dp.toPx(), refH * 0.42f))
                    val padTop = ceil(max(12.dp.toPx(), refH * 0.36f))
                    val padBottom = ceil(max(18.dp.toPx(), refH * 0.86f))
                    val canvasW = ceil(w + padX * 2f).toInt().coerceAtLeast(4)
                    val canvasH = ceil(h + padTop + padBottom).toInt().coerceAtLeast(4)
                    val cornerPx = if (resolvedRadius == null) {
                        min(w, h) * 0.5f
                    } else {
                        resolvedRadius.toPx().coerceAtMost(min(w, h) * 0.5f)
                    }
                    val densityPx = density.density
                    // Stacked vertical group keeps single-row shadow & bevel proportions (STACKED in glass-button-group.tsx)
                    val unitOverride = if (vertical) (rowH / 120f) else null

                    onDrawBehind {
                        val pc = pressAnim.value.coerceIn(0f, 1f)
                        val touch = touchLocal ?: Offset(w * 0.5f, h * 0.5f)
                        val anchor = lightAnchor ?: touch
                        val glowVal = glowAmountAnim.value.coerceIn(0f, 1.2f)
                        val glowSpread = glowSpreadAnim.value.coerceIn(0f, 1f)
                        val lightVal = lightAnim.value.coerceIn(0f, 1.2f)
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
                                    val effFrost = if (!enabled) max(resolvedTint, 0.72f) else resolvedTint
                                    val eff = LiquidGlassExactLensApi33.createEffect(
                                        shader = shader,
                                        canvasW = canvasW.toFloat(),
                                        canvasH = canvasH.toFloat(),
                                        centerX = padX + w * 0.5f,
                                        centerY = padTop + h * 0.5f,
                                        halfW = w * 0.5f,
                                        halfH = h * 0.5f,
                                        cornerPx = cornerPx,
                                        devicePx = densityPx,
                                        press = pc,
                                        clear = true,
                                        frostCover = effFrost,
                                        surface = surfaceColor,
                                        color = glassColor,
                                        pointerX = padX + touch.x,
                                        pointerY = padTop + touch.y,
                                        anchorX = padX + anchor.x,
                                        anchorY = padTop + anchor.y,
                                        glowStrength = glowVal,
                                        glowSpread = glowSpread,
                                        lightStrength = lightVal * (if (dark) 0.22f else 0.36f),
                                        dark = dark,
                                        disabled = !enabled,
                                        unitOverride = unitOverride,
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
                            } else if (!clear || !enabled) {
                                val eff = LiquidGlassExactLensApi33.createEffect(
                                    shader = shader,
                                    canvasW = canvasW.toFloat(),
                                    canvasH = canvasH.toFloat(),
                                    centerX = padX + w * 0.5f,
                                    centerY = padTop + h * 0.5f,
                                    halfW = w * 0.5f,
                                    halfH = h * 0.5f,
                                    cornerPx = cornerPx,
                                    devicePx = densityPx,
                                    press = pc,
                                    clear = false,
                                    frostCover = 0f,
                                    surface = surfaceColor,
                                    color = glassColor,
                                    pointerX = padX + touch.x,
                                    pointerY = padTop + touch.y,
                                    anchorX = padX + anchor.x,
                                    anchorY = padTop + anchor.y,
                                    glowStrength = glowVal,
                                    glowSpread = glowSpread,
                                    lightStrength = lightVal * (if (dark) 0.22f else 0.34f),
                                    dark = dark,
                                    disabled = !enabled,
                                    unitOverride = unitOverride,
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

                        if (!drewAgsl) {
                            val fill = when {
                                !enabled -> disabledGlassColor
                                clear && dark -> Color.White.copy(alpha = (0.08f + 0.34f * resolvedTint + 0.08f * pc).coerceIn(0.06f, 0.92f))
                                clear -> Color.White.copy(alpha = (0.24f + 0.62f * resolvedTint + 0.10f * pc).coerceIn(0.18f, 0.94f))
                                else -> glassColor
                            }
                            drawRoundRect(fill, Offset.Zero, Size(w, h), CornerRadius(cornerPx, cornerPx))
                            if (lightVal > 0.01f) {
                                drawRoundRect(
                                    Brush.radialGradient(
                                        0f to Color.White.copy(alpha = 0.36f * lightVal),
                                        1f to Color.Transparent,
                                        center = anchor,
                                        radius = max(w, h) * 0.85f,
                                    ),
                                    Offset.Zero,
                                    Size(w, h),
                                    CornerRadius(cornerPx, cornerPx),
                                )
                            }
                            val rim = Brush.linearGradient(
                                0f to Color.White.copy(alpha = if (dark) 0.34f else 0.88f),
                                0.5f to Color.Black.copy(alpha = if (dark) 0.10f else 0.12f),
                                1f to Color.White.copy(alpha = if (dark) 0.26f else 0.76f),
                            )
                            drawRoundRect(
                                rim,
                                Offset(0.5f, 0.5f),
                                Size(w - 1f, h - 1f),
                                CornerRadius(cornerPx, cornerPx),
                                style = Stroke(1.dp.toPx()),
                            )
                        }
                    }
                }
                .clip(shape)
                .padding(size.bodyPadding),
            contentAlignment = Alignment.Center,
        ) {
            if (vertical) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    content()
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    content()
                }
            }
        }
    }
}

/**
 * One action inside [ExactLiquidGlassButtonGroup] (`GlassButtonGroupItem`).
 * - Plain button lying inside the shared glass (no fill of its own).
 * - When [reveal] is set on an icon button, it sits square at rest (`itemHeight × itemHeight`),
 *   and on hover / focus / tap smoothly expands its horizontal padding & clips open the word
 *   over exact 320ms cubic-bezier(0.4, 0, 0.6, 1) (`GLASS_REVEAL`), staying open 1200ms after touch!
 * - Set [revealForceOpen] = true to keep the word open continuously (`--glass-open: 1`).
 */
@Composable
internal fun ExactLiquidGlassButtonGroupItem(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    label: String? = null,
    reveal: String? = null,
    revealForceOpen: Boolean = false,
    contentDescriptionText: String? = null,
    enabled: Boolean = true,
) {
    val group = LocalExactButtonGroup.current
    val size = group.size
    val effectiveEnabled = group.enabled && enabled
    val fgColor = if (effectiveEnabled) group.contentColor else group.contentColor.copy(alpha = 0.40f)
    val animate = glassAnimationsEnabled()
    val vibrate = rememberGlassHaptic()
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    var touchOpen by remember { mutableStateOf(false) }
    var closeJob by remember { mutableStateOf<Job?>(null) }

    val isReveal = reveal != null
    val shown = if (isReveal) (revealForceOpen || touchOpen || hovered || focused) else false
    val openProgress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = if (animate) tween(EXACT_GLASS_REVEAL_MS, easing = ExactGlassRevealEasing) else tween(0),
        label = "glass-reveal",
    )

    val padH = when {
        isReveal -> size.itemPadH * openProgress
        label.isNullOrEmpty() && iconRes != null -> 0.dp
        else -> size.itemPadH
    }
    val accessibleName = contentDescriptionText ?: reveal ?: label

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = size.itemHeight, minHeight = size.itemHeight)
            .height(size.itemHeight)
            .clip(CircleShape)
            .hoverable(interactionSource = interaction, enabled = effectiveEnabled)
            .focusable(interactionSource = interaction, enabled = effectiveEnabled)
            .onFocusChanged { if (!it.isFocused && !touchOpen) touchOpen = false }
            .semantics {
                role = Role.Button
                if (accessibleName != null) contentDescription = accessibleName
                if (!effectiveEnabled) disabled()
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = effectiveEnabled,
                onClick = {
                    vibrate()
                    if (isReveal && !revealForceOpen) {
                        closeJob?.cancel()
                        touchOpen = true
                        closeJob = scope.launch {
                            delay(EXACT_GLASS_TOUCH_HOLD_MS)
                            touchOpen = false
                        }
                    }
                    onClick()
                },
            )
            .padding(horizontal = padH),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(size.iconSize),
                    colorFilter = ColorFilter.tint(fgColor),
                )
            }
            if (isReveal && reveal != null) {
                // Exact GlassReveal (keep=true): far edge cuts the word cleanly; nothing slides.
                ExactRevealClipWord(
                    progress = openProgress,
                    gap = size.gap,
                    word = reveal,
                    color = fgColor,
                    fontSizeSp = size.fontSizeSp,
                )
            } else if (!label.isNullOrEmpty()) {
                if (iconRes != null) Spacer(Modifier.width(size.gap))
                ExactLiquidGlassSwapText(
                    text = label,
                    color = fgColor,
                    fontSizeSp = size.fontSizeSp,
                )
            }
        }
    }
}

@Composable
private fun ExactRevealClipWord(
    progress: Float,
    gap: Dp,
    word: String,
    color: Color,
    fontSizeSp: Float,
) {
    val clamped = progress.coerceIn(0f, 1f)
    Layout(
        modifier = Modifier
            .clipToBounds()
            .graphicsLayer { alpha = clamped },
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(gap))
                Text(
                    text = word,
                    color = color,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp + 4f).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        },
    ) { measurables, constraints ->
        val unbounded = constraints.copy(minWidth = 0, maxWidth = Int.MAX_VALUE)
        val placeable = measurables.first().measure(unbounded)
        val currentW = (placeable.width * clamped).roundToInt().coerceIn(0, constraints.maxWidth)
        layout(currentW, placeable.height) {
            if (currentW > 0) placeable.placeRelative(0, 0)
        }
    }
}

/** Hairline separator inside [ExactLiquidGlassButtonGroup] (`GlassButtonGroupSeparator`). */
@Composable
internal fun ExactLiquidGlassButtonGroupSeparator(modifier: Modifier = Modifier) {
    val group = LocalExactButtonGroup.current
    val sepColor = group.contentColor.copy(alpha = 0.20f)
    if (group.vertical) {
        Box(
            modifier
                .padding(horizontal = 10.dp, vertical = 2.dp)
                .width(group.size.itemHeight)
                .height(1.dp)
                .background(sepColor),
        )
    } else {
        Box(
            modifier
                .padding(horizontal = 2.dp)
                .width(1.dp)
                .height(group.size.separatorHeight)
                .background(sepColor),
        )
    }
}

/** Non-interactive label/count inside [ExactLiquidGlassButtonGroup] (`GlassButtonGroupText`). */
@Composable
internal fun ExactLiquidGlassButtonGroupText(
    text: String,
    modifier: Modifier = Modifier,
) {
    val group = LocalExactButtonGroup.current
    val size = group.size
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = size.itemHeight, minHeight = size.itemHeight)
            .height(size.itemHeight)
            .padding(horizontal = size.itemPadH),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = group.contentColor.copy(alpha = 0.70f),
            fontSize = size.fontSizeSp.sp,
            lineHeight = (size.fontSizeSp + 4f).sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

// =================================================================================================
// Morphing GlassMenu (opening: 'grow', exact MENU constants from engine.ts & glass-popup.tsx)
// Used by the 4th button ("More ...") in the Button Group Hero demo!
// =================================================================================================

internal data class ExactGlassMenuEntry(
    val label: String,
    val iconRes: Int? = null,
    val destructive: Boolean = false,
    val separatorBefore: Boolean = false,
    val onSelect: () -> Unit,
)

/**
 * Pure math helpers for exact `MENU` grow-morph animation (unit-testable).
 * Mirrors `MENU` in engine.ts lines 833–869 verbatim:
 * - lead = 1.6: leading edge goes as `1 - (1 - p)^1.6`
 * - follow = 1.4: trailing edge goes as `p^1.4`
 * - round = 0.34, roundFrom = 0.35, roundUntil = 0.80
 * - labelFrom = 0.02, labelTo = 0.30, labelBlur = 3dp
 * - contentFrom = 0.40, contentTo = 0.90, contentBlur = 6dp
 */
internal object ExactGlassMenuMath {
    const val LEAD = 1.6f
    const val FOLLOW = 1.4f
    const val ROUND = 0.34f
    const val ROUND_FROM = 0.35f
    const val ROUND_UNTIL = 0.80f
    const val LABEL_FROM = 0.02f
    const val LABEL_TO = 0.24f
    const val CONTENT_FROM = 0.24f
    const val CONTENT_TO = 0.78f
    const val OPEN_BOUNCE = 0.14f
    const val CLOSE_BOUNCE = 0.06f

    fun smoothstep(a: Float, b: Float, v: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun leadProgress(p: Float): Float {
        val c = p.coerceIn(0f, 1f)
        val base = 1f - (1f - c).pow(LEAD)
        val over = (p - 1f).coerceAtLeast(0f)
        return base + over
    }

    fun followProgress(p: Float): Float {
        val c = p.coerceIn(0f, 1f)
        val base = c.pow(FOLLOW)
        val over = (p - 1f).coerceAtLeast(0f)
        return base + over
    }

    fun cornerRadius(p: Float, currentMinSide: Float, startR: Float, endR: Float): Float {
        val linearR = startR + (endR - startR) * p.coerceIn(0f, 1f)
        val floorR = currentMinSide * ROUND
        val release = smoothstep(ROUND_FROM, ROUND_UNTIL, p)
        return max(linearR, floorR * (1f - release) + endR * release).coerceAtMost(currentMinSide * 0.5f)
    }

    fun triggerLabelAlpha(p: Float): Float = 1f - smoothstep(LABEL_FROM, LABEL_TO, p)
    fun contentAlpha(p: Float): Float = smoothstep(CONTENT_FROM, CONTENT_TO, p)
    fun openOmega(period: Float): Float = (2.0 * PI / period).toFloat()
}

/**
 * A single-body [ExactLiquidGlassButtonGroup] trigger (e.g. `More ...`) whose glass body
 * literally pours and grows into a rounded-3xl frosted Liquid Glass menu (`opening: 'grow'`),
 * and shrinks back along the exact reverse path on item selection or outside dismiss.
 */
@Composable
internal fun ExactLiquidGlassMenuButtonGroup(
    iconRes: Int,
    contentDescriptionText: String,
    entries: List<ExactGlassMenuEntry>,
    modifier: Modifier = Modifier,
    size: ExactGlassButtonGroupSize = ExactGlassButtonGroupSize.MD,
    material: LiquidGlassMaterial = LiquidGlassMaterial.TINTED,
    tint: Float = 0f,
    tintedColor: Color = Color.White,
    tintedContentColor: Color = Color(0xff171717),
    disabled: Boolean = false,
    tempo: ExactGlassTempo = LocalExactGlassTempo.current,
) {
    val dark = glassIsDark
    val density = LocalDensity.current
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    val animate = glassAnimationsEnabled()
    val vibrate = rememberGlassHaptic()
    val config = LocalConfiguration.current
    val latestEntries by rememberUpdatedState(entries)

    var triggerBoundsInWindow by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val hostLoc = remember { IntArray(2) }
    var triggerScreenRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var popupMounted by remember { mutableStateOf(false) }
    var popupMeasured by remember { mutableStateOf(false) }
    var targetOpen by remember { mutableStateOf(false) }

    val openSpring = remember { ExactSpringState(0f, 0f) }
    var openVal by remember { mutableFloatStateOf(0f) }
    var closingContentAlpha by remember { mutableFloatStateOf(1f) }
    var simJob by remember { mutableStateOf<Job?>(null) }

    fun snapshotTriggerScreenRect() {
        val b = triggerBoundsInWindow ?: return
        hostView.rootView.getLocationOnScreen(hostLoc)
        triggerScreenRect = androidx.compose.ui.geometry.Rect(
            left = hostLoc[0] + b.left,
            top = hostLoc[1] + b.top,
            right = hostLoc[0] + b.right,
            bottom = hostLoc[1] + b.bottom,
        )
    }

    fun runMorph(opening: Boolean) {
        if (opening) {
            snapshotTriggerScreenRect()
            if (!popupMounted) {
                openSpring.x = 0f
                openSpring.v = 0f
                openVal = 0f
                popupMeasured = false
            }
            popupMounted = true
            closingContentAlpha = 1f
        }
        targetOpen = opening
        simJob?.cancel()
        simJob = scope.launch {
            if (!animate) {
                openSpring.x = if (opening) 1f else 0f
                openSpring.v = 0f
                openVal = openSpring.x
                if (!opening) {
                    popupMounted = false
                    popupMeasured = false
                }
                return@launch
            }
            var lastNanos = withFrameNanos { it }
            var closeElapsed = 0f
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                lastNanos = now
                if (!opening) {
                    closeElapsed += dt
                    closingContentAlpha = (1f - closeElapsed / 0.09f).coerceIn(0f, 1f)
                }
                val period = if (opening) tempo.menuOpenPeriod else tempo.menuClosePeriod
                val zeta = if (opening) 1f - ExactGlassMenuMath.OPEN_BOUNCE else 1f - ExactGlassMenuMath.CLOSE_BOUNCE
                val moving = stepExactSpring(openSpring, if (opening) 1f else 0f, ExactGlassMenuMath.openOmega(period), zeta, dt)
                openVal = openSpring.x.coerceIn(0f, 1.16f)
                if (!moving) {
                    if (!opening) {
                        popupMounted = false
                        popupMeasured = false
                    }
                    break
                }
            }
        }
    }

    val trigAlpha = if (popupMounted && popupMeasured) ExactGlassMenuMath.triggerLabelAlpha(openVal) else 1f
    val trigBlurDp = if (popupMounted && popupMeasured) ((1f - trigAlpha) * 3f).dp else 0.dp

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                triggerBoundsInWindow = coords.boundsInWindow()
                if (!popupMounted) snapshotTriggerScreenRect()
            },
    ) {
        Box(
            Modifier.graphicsLayer {
                // Only hide original trigger once the popup glass has measured and started pouring over it!
                alpha = if (popupMounted && popupMeasured && openVal > 0.02f) 0f else 1f
            },
        ) {
            ExactLiquidGlassButtonGroup(
                size = size,
                material = material,
                tint = tint,
                tintedColor = tintedColor,
                tintedContentColor = tintedContentColor,
                disabled = disabled,
                tempo = tempo,
            ) {
                ExactLiquidGlassButtonGroupItem(
                    onClick = { if (!targetOpen) runMorph(true) },
                    iconRes = iconRes,
                    contentDescriptionText = contentDescriptionText,
                    modifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && trigBlurDp.value > 0.2f) {
                        Modifier.blur(trigBlurDp).graphicsLayer { alpha = trigAlpha }
                    } else {
                        Modifier.graphicsLayer { alpha = trigAlpha }
                    },
                )
            }
        }

        // Keep Popup INSIDE the single root Box so parent Row/spacedBy never sees a 2nd child and siblings NEVER shift!
        if (popupMounted) {
            val windowOriginProvider = remember {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize,
                    ): IntOffset = IntOffset.Zero
                }
            }

            Popup(
                popupPositionProvider = windowOriginProvider,
                onDismissRequest = { if (targetOpen) runMorph(false) },
                properties = PopupProperties(focusable = true, clippingEnabled = false),
            ) {
                val popupView = LocalView.current
                val popupLoc = remember { IntArray(2) }
                var popupOriginX by remember { mutableFloatStateOf(0f) }
                var popupOriginY by remember { mutableFloatStateOf(0f) }
                var popupCanvasW by remember { mutableFloatStateOf(with(density) { config.screenWidthDp.dp.toPx() }) }
                var popupCanvasH by remember { mutableFloatStateOf(with(density) { config.screenHeightDp.dp.toPx() }) }

                val anchorScreen = triggerScreenRect
                val aLeft = ((anchorScreen?.left ?: (popupCanvasW * 0.5f - 20f)) - popupOriginX)
                val aTop = ((anchorScreen?.top ?: (popupCanvasH * 0.4f)) - popupOriginY)
                val aW = (anchorScreen?.width ?: with(density) { 40.dp.toPx() }).coerceAtLeast(24f)
                val aH = (anchorScreen?.height ?: with(density) { 40.dp.toPx() }).coerceAtLeast(24f)
                val aRight = aLeft + aW
                val aBottom = aTop + aH

                val maxLabelLen = latestEntries.maxOfOrNull { it.label.length } ?: 8
                val desiredMenuWDp = (188 + ((maxLabelLen - 6).coerceAtLeast(0) * 8)).coerceIn(188, 248).dp
                val menuW = with(density) { desiredMenuWDp.toPx() }.coerceAtMost((popupCanvasW - 24f).coerceAtLeast(160f))
                val sepCount = latestEntries.count { it.separatorBefore }
                val rowH = with(density) { 40.dp.toPx() }
                val padMenu = with(density) { 6.dp.toPx() }
                val sepH = with(density) { 9.dp.toPx() }
                val sideOffsetPx = with(density) { 6.dp.toPx() }
                val menuH = padMenu * 2f + latestEntries.size * rowH + sepCount * sepH

                // Always open downward below trigger by default; only flip upward when space below is insufficient
                val spaceBelow = popupCanvasH - (aBottom + sideOffsetPx)
                val openBelow = spaceBelow >= (menuH + 16f) || spaceBelow >= aTop
                val minRight = menuW + 12f
                val maxRight = (popupCanvasW - 12f).coerceAtLeast(minRight)
                val targetRight = aRight.coerceIn(minRight, maxRight)
                val targetLeft = (targetRight - menuW).coerceAtLeast(12f)
                val targetTop = if (openBelow) {
                    (aBottom + sideOffsetPx).coerceAtMost((popupCanvasH - menuH - 12f).coerceAtLeast(12f))
                } else {
                    (aTop - sideOffsetPx - menuH).coerceAtLeast(12f)
                }
                val targetBottom = targetTop + menuH

                val p = openVal
                val lead = ExactGlassMenuMath.leadProgress(p)
                val follow = ExactGlassMenuMath.followProgress(p)

                val curLeft = aLeft + (targetLeft - aLeft) * lead
                val curRight = aRight + (targetRight - aRight) * follow
                val curTop = if (openBelow) {
                    aTop + (targetTop - aTop) * follow
                } else {
                    aTop + (targetTop - aTop) * lead
                }
                val curBottom = if (openBelow) {
                    aBottom + (targetBottom - aBottom) * lead
                } else {
                    aBottom + (targetBottom - aBottom) * follow
                }

                val curW = (curRight - curLeft).coerceAtLeast(aW * 0.85f)
                val curH = (curBottom - curTop).coerceAtLeast(aH * 0.85f)
                val startR = min(aW, aH) * 0.5f
                val endR = with(density) { 24.dp.toPx() }
                val curR = ExactGlassMenuMath.cornerRadius(p, min(curW, curH), startR, endR)
                val curRDp = with(density) { curR.toDp() }
                val menuShape = RoundedCornerShape(curRDp)

                val contentAlpha = if (targetOpen) {
                    ExactGlassMenuMath.contentAlpha(p)
                } else {
                    min(ExactGlassMenuMath.contentAlpha(p), closingContentAlpha)
                }
                val contentBlurDp = ((1f - contentAlpha) * 6f).dp
                val menuAlpha = resolveGlassSurfaceAlpha(if (dark) 0.91f else 0.94f)
                val menuBgColor = if (dark) Color(0xff1c1e24).copy(alpha = menuAlpha) else Color.White.copy(alpha = menuAlpha)
                val menuBorderColor = if (dark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.08f)
                val itemFg = if (dark) Color.White else Color(0xff171717)
                val destructiveFg = if (dark) Color(0xfff87171) else Color(0xffdc2626)

                Box(
                    Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            popupView.rootView.getLocationOnScreen(popupLoc)
                            val boxInWin = coords.positionInWindow()
                            popupOriginX = popupLoc[0] + boxInWin.x
                            popupOriginY = popupLoc[1] + boxInWin.y
                            popupCanvasW = coords.size.width.toFloat().coerceAtLeast(1f)
                            popupCanvasH = coords.size.height.toFloat().coerceAtLeast(1f)
                            if (!popupMeasured) popupMeasured = true
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { if (targetOpen) runMorph(false) },
                        ),
                ) {
                    Box(
                        Modifier
                            .offset { IntOffset(curLeft.roundToInt(), curTop.roundToInt()) }
                            .size(with(density) { curW.toDp() }, with(density) { curH.toDp() })
                            .graphicsLayer { alpha = if (popupMeasured) 1f else 0f }
                            .drawWithCache {
                                val w = this.size.width
                                val h = this.size.height
                                val r = curR.coerceAtMost(min(w, h) * 0.5f)
                                val outline = menuShape.createOutline(this.size, layoutDirection, this)
                                val mask = outlineToPath(outline)
                                val useBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                                val farPaint = if (useBlur) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.Black.copy(alpha = if (dark) 0.34f else 0.105f).toArgb()
                                    maskFilter = BlurMaskFilter(24.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                                } else null
                                val nearPaint = if (useBlur) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.Black.copy(alpha = if (dark) 0.18f else 0.045f).toArgb()
                                    maskFilter = BlurMaskFilter(7.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                                } else null
                                val farDy = 12.dp.toPx()
                                val nearDy = 3.dp.toPx()
                                onDrawBehind {
                                    clipPath(mask, ClipOp.Difference) {
                                        if (farPaint != null && nearPaint != null) {
                                            drawIntoCanvas { c ->
                                                c.nativeCanvas.drawRoundRect(2f, farDy, w - 2f, h + farDy, r, r, farPaint)
                                                c.nativeCanvas.drawRoundRect(1f, nearDy, w - 1f, h + nearDy, r, r, nearPaint)
                                            }
                                        }
                                    }
                                    drawRoundRect(menuBgColor, Offset.Zero, Size(w, h), CornerRadius(r, r))
                                    drawRoundRect(
                                        Brush.verticalGradient(
                                            0f to Color.White.copy(alpha = if (dark) 0.10f else 0.45f),
                                            0.35f to Color.Transparent,
                                            1f to Color(0xfffff2e4).copy(alpha = if (dark) 0.03f else 0.08f),
                                        ),
                                        Offset.Zero,
                                        Size(w, h),
                                        CornerRadius(r, r),
                                    )
                                    drawRoundRect(
                                        menuBorderColor,
                                        Offset(0.5f, 0.5f),
                                        Size(w - 1f, h - 1f),
                                        CornerRadius(r, r),
                                        style = Stroke(0.8.dp.toPx()),
                                    )
                                }
                            }
                            .clip(menuShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {},
                            ),
                    ) {
                        if (trigAlpha > 0.01f) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Image(
                                    painter = painterResource(iconRes),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(size.iconSize)
                                        .then(
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && trigBlurDp.value > 0.2f) {
                                                Modifier.blur(trigBlurDp)
                                            } else Modifier,
                                        )
                                        .graphicsLayer { alpha = trigAlpha },
                                    colorFilter = ColorFilter.tint(if (material == LiquidGlassMaterial.CLEAR) GlassInk else tintedContentColor),
                                )
                            }
                        }

                        if (contentAlpha > 0.01f) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(6.dp)
                                    .then(
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && contentBlurDp.value > 0.25f) {
                                            Modifier.blur(contentBlurDp)
                                        } else Modifier,
                                    ),
                            ) {
                                latestEntries.forEachIndexed { idx, entry ->
                                    if (entry.separatorBefore) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                                .height(1.dp)
                                                .background(itemFg.copy(alpha = 0.15f)),
                                        )
                                    }
                                    val itemStagger = ((contentAlpha - idx * 0.05f) / 0.78f).coerceIn(0f, 1f)
                                    val rowInteraction = remember { MutableInteractionSource() }
                                    val rowPressed by rowInteraction.collectIsPressedAsState()
                                    val rowFg = if (entry.destructive) destructiveFg else itemFg
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp)
                                            .graphicsLayer {
                                                alpha = itemStagger
                                                translationY = (1f - itemStagger) * with(density) { 6.dp.toPx() }
                                            }
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (rowPressed) itemFg.copy(alpha = 0.10f) else Color.Transparent)
                                            .clickable(
                                                interactionSource = rowInteraction,
                                                indication = null,
                                                onClick = {
                                                    vibrate()
                                                    entry.onSelect()
                                                    runMorph(false)
                                                },
                                            )
                                            .padding(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (entry.iconRes != null) {
                                            Image(
                                                painter = painterResource(entry.iconRes),
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                colorFilter = ColorFilter.tint(rowFg),
                                            )
                                        }
                                        Text(
                                            text = entry.label,
                                            color = rowFg,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
