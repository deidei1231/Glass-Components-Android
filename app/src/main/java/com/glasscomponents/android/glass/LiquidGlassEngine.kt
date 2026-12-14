package com.glasscomponents.android.glass

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh
import kotlinx.coroutines.launch

/**
 * Optical material presets modeled after Liquid Glass UI (liquidglass.onemorethink.dev).
 * - CLEAR: crystal-clear refracting lens with RGB chromatic dispersion and crisp studio rim.
 * - TINTED: colored refracting lens (blue, emerald, ruby, charcoal) that bends the backdrop through a tint.
 * - FROSTED: blurred frosted glass surface (Card, Dialog, Input, Popover, Toast) whose bevel rim pulls the backdrop inward.
 */
internal enum class LiquidGlassMaterial {
    CLEAR,
    TINTED,
    FROSTED,
}

/**
 * Optical parameters for a single Liquid Glass surface.
 * Values mirror the hero shader constants from liquidglass.onemorethink.dev/docs.
 */
internal data class LiquidGlassOptics(
    val material: LiquidGlassMaterial = LiquidGlassMaterial.CLEAR,
    val tint: Color = Color.Transparent,
    val tintStrength: Float = 0f,
    val bevelDp: Dp = 14.dp,
    val refractionDp: Dp = 10.dp,
    val magnification: Float = 0.08f,
    val dispersion: Float = 0.24f,
    val frostBlurDp: Dp = 0.dp,
    val frostMix: Float = 0f,
    val rimIntensity: Float = 0.72f,
    val topReflection: Float = 0.26f,
    val innerShading: Float = 0.14f,
    val causticStrength: Float = 0.16f,
    val shadowOpacity: Float = 0.14f,
    val shadowBlurDp: Dp = 12.dp,
    val shadowOffsetYDp: Dp = 4.dp,
    val saturation: Float = 1.12f,
)

/** Shared Liquid Glass spring presets matching liquidglass.onemorethink.dev physics.ts. */
internal object LiquidGlassSprings {
    // Press spring (omega ~16, zeta ~0.60)
    val Press = spring<Float>(dampingRatio = 0.60f, stiffness = 280f)
    // Out-of-phase X/Y wobble springs so glass swells organically like a drop of liquid
    val SwellX = spring<Float>(dampingRatio = 0.44f, stiffness = 310f)
    val SwellY = spring<Float>(dampingRatio = 0.36f, stiffness = 175f)
    // Gel-pull release spring
    val GelPull = spring<Float>(dampingRatio = 0.48f, stiffness = 320f)
    // Lens travel spring for Tabs / Switch / Slider
    val Travel = spring<Float>(dampingRatio = 0.64f, stiffness = 380f)
    // Dialog / Popover rise spring with subtle overshoot
    val Rise = spring<Float>(dampingRatio = 0.66f, stiffness = 340f)
    val RiseSize = spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.68f, stiffness = 340f)
    // Sheet / Accordion fluid settle
    val Settle = spring<Float>(dampingRatio = 0.78f, stiffness = 360f)
    val SettleSize = spring<androidx.compose.ui.unit.IntSize>(dampingRatio = 0.78f, stiffness = 360f)
    val SettleDp = spring<Dp>(dampingRatio = 0.78f, stiffness = 360f)
}

internal fun liquidGlassPreset(
    material: LiquidGlassMaterial,
    dark: Boolean,
    tint: Color = Color.Transparent,
): LiquidGlassOptics = when (material) {
    LiquidGlassMaterial.CLEAR -> LiquidGlassOptics(
        material = LiquidGlassMaterial.CLEAR,
        tint = if (tint != Color.Transparent) tint else if (dark) Color(0xff1e222b) else Color.White,
        tintStrength = if (tint != Color.Transparent) 0.18f else if (dark) 0.22f else 0.12f,
        bevelDp = 13.dp,
        refractionDp = 11.dp,
        magnification = 0.09f,
        dispersion = 0.28f,
        frostBlurDp = 0.dp,
        frostMix = 0f,
        rimIntensity = if (dark) 0.78f else 0.84f,
        topReflection = if (dark) 0.24f else 0.32f,
        innerShading = if (dark) 0.16f else 0.12f,
        causticStrength = if (dark) 0.16f else 0.20f,
        shadowOpacity = if (dark) 0.36f else 0.14f,
        shadowBlurDp = 11.dp,
        shadowOffsetYDp = 4.dp,
        saturation = 1.18f,
    )
    LiquidGlassMaterial.TINTED -> {
        val effectiveTint = if (tint != Color.Transparent) tint else Color(0xff2563eb)
        LiquidGlassOptics(
            material = LiquidGlassMaterial.TINTED,
            tint = effectiveTint,
            tintStrength = if (dark) 0.68f else 0.72f,
            bevelDp = 13.dp,
            refractionDp = 9.dp,
            magnification = 0.06f,
            dispersion = 0.20f,
            frostBlurDp = 2.dp,
            frostMix = 0.12f,
            rimIntensity = 0.82f,
            topReflection = 0.28f,
            innerShading = 0.14f,
            causticStrength = 0.22f,
            shadowOpacity = if (dark) 0.38f else 0.20f,
            shadowBlurDp = 12.dp,
            shadowOffsetYDp = 4.dp,
            saturation = 1.15f,
        )
    }
    LiquidGlassMaterial.FROSTED -> LiquidGlassOptics(
        material = LiquidGlassMaterial.FROSTED,
        tint = if (tint != Color.Transparent) tint else if (dark) Color(0xff171a22) else Color(0xfff9fafc),
        tintStrength = if (tint != Color.Transparent) 0.54f else if (dark) 0.66f else 0.64f,
        bevelDp = 16.dp,
        refractionDp = 9.dp,
        magnification = 0.03f,
        dispersion = 0.16f,
        frostBlurDp = if (dark) 16.dp else 14.dp,
        frostMix = if (dark) 0.56f else 0.52f,
        rimIntensity = if (dark) 0.58f else 0.72f,
        topReflection = if (dark) 0.18f else 0.24f,
        innerShading = if (dark) 0.14f else 0.10f,
        causticStrength = if (dark) 0.12f else 0.14f,
        shadowOpacity = if (dark) 0.44f else 0.14f,
        shadowBlurDp = 18.dp,
        shadowOffsetYDp = 7.dp,
        saturation = 1.08f,
    )
}

/**
 * Interactive liquid gel state: out-of-phase X/Y wobble swell + elastic finger pull.
 */
@Stable
internal class LiquidGlassGelState {
    val scaleX = Animatable(1f)
    val scaleY = Animatable(1f)
    val pullX = Animatable(0f)
    val pullY = Animatable(0f)
    val press = Animatable(0f)
    var pointerPos by mutableStateOf<Offset?>(null)
}

@Composable
internal fun rememberLiquidGlassGel(
    pressed: Boolean,
    enabled: Boolean,
    swellX: Float = 1.045f,
    swellY: Float = 1.065f,
): LiquidGlassGelState {
    val state = remember { LiquidGlassGelState() }
    val animate = glassAnimationsEnabled()
    LaunchedEffect(pressed, enabled, animate) {
        if (!enabled || !animate) {
            state.scaleX.snapTo(1f)
            state.scaleY.snapTo(1f)
            state.press.snapTo(if (pressed && enabled) 1f else 0f)
            return@LaunchedEffect
        }
        if (pressed) {
            launch { state.press.animateTo(1f, LiquidGlassSprings.Press) }
            launch { state.scaleX.animateTo(swellX, LiquidGlassSprings.SwellX) }
            launch { state.scaleY.animateTo(swellY, LiquidGlassSprings.SwellY) }
        } else {
            launch { state.press.animateTo(0f, LiquidGlassSprings.Press) }
            launch { state.scaleX.animateTo(1f, LiquidGlassSprings.SwellX) }
            launch { state.scaleY.animateTo(1f, LiquidGlassSprings.SwellY) }
        }
    }
    return state
}

/**
 * Applies elastic gel-pull tracking + out-of-phase liquid wobble transform.
 * Hold and nudge slightly: the glass stretches gently toward your finger, then springs back like gel.
 */
internal fun Modifier.liquidGlassGelTransform(
    gel: LiquidGlassGelState,
    enabled: Boolean,
    allowPull: Boolean = true,
    maxPullDp: Dp = 6.dp,
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val animate = glassAnimationsEnabled()
    val pullModifier = if (!enabled) Modifier else Modifier.pointerInput(gel, allowPull, animate) {
        val maxPullPx = maxPullDp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            gel.pointerPos = down.position
            val start = down.position
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    if (allowPull && animate) {
                        scope.launch { gel.pullX.animateTo(0f, LiquidGlassSprings.GelPull) }
                        scope.launch { gel.pullY.animateTo(0f, LiquidGlassSprings.GelPull) }
                    } else {
                        scope.launch {
                            gel.pullX.snapTo(0f)
                            gel.pullY.snapTo(0f)
                        }
                    }
                    break
                }
                gel.pointerPos = change.position
                if (allowPull && animate) {
                    val dx = change.position.x - start.x
                    val dy = change.position.y - start.y
                    val tx = (tanh((dx / (maxPullPx * 2.2f)).toDouble()) * maxPullPx).toFloat()
                    val ty = (tanh((dy / (maxPullPx * 2.2f)).toDouble()) * maxPullPx).toFloat()
                    scope.launch {
                        gel.pullX.snapTo(tx)
                        gel.pullY.snapTo(ty)
                    }
                }
            }
        }
    }
    pullModifier.graphicsLayer {
        val stretchX = 1f + (kotlin.math.abs(gel.pullX.value) / max(size.width, 60f)) * 0.12f
        val stretchY = 1f + (kotlin.math.abs(gel.pullY.value) / max(size.height, 40f)) * 0.12f
        scaleX = gel.scaleX.value * stretchX
        scaleY = gel.scaleY.value * stretchY
        translationX = gel.pullX.value
        translationY = gel.pullY.value
    }
}

/**
 * Full optical Liquid Glass surface modifier (API 33+ AGSL RenderEffect refraction + dispersion + blur chain,
 * with high-craft API 27–32 Canvas optical fallback).
 */
@Composable
internal fun Modifier.liquidGlassSurface(
    shape: Shape,
    optics: LiquidGlassOptics,
    dark: Boolean = glassIsDark,
    enabled: Boolean = true,
    pressProgress: () -> Float = { 0f },
    pointerPosition: () -> Offset? = { null },
    overrideRefractionScale: () -> Float = { 1f },
    overrideFrostMix: (() -> Float)? = null,
): Modifier {
    val backdrop = LocalGlassBackdrop.current
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdrop != null
    val useCompatBackdrop = !useAgsl && backdrop != null
    val shader = remember(useAgsl) {
        if (useAgsl) LiquidGlassOpticalApi33.createShader() else null
    }
    val lensLayer = if (useAgsl || useCompatBackdrop) rememberGraphicsLayer() else null
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }

    return onGloballyPositioned { coordinates.value = it }.drawWithCache {
        if (size.minDimension <= 1f) return@drawWithCache onDrawBehind {}
        val opacity = if (enabled) 1f else 0.48f
        val outline = shape.createOutline(size, layoutDirection, this)
        val clipMask = outlineToPath(outline)
        val rounded = outline as? Outline.Rounded
        val tl = (rounded?.roundRect?.topLeftCornerRadius?.x ?: (if (shape == androidx.compose.foundation.shape.CircleShape) size.minDimension * 0.5f else 0f))
            .coerceAtMost(size.minDimension * 0.5f)
        val tr = (rounded?.roundRect?.topRightCornerRadius?.x ?: tl).coerceAtMost(size.minDimension * 0.5f)
        val br = (rounded?.roundRect?.bottomRightCornerRadius?.x ?: tl).coerceAtMost(size.minDimension * 0.5f)
        val bl = (rounded?.roundRect?.bottomLeftCornerRadius?.x ?: tl).coerceAtMost(size.minDimension * 0.5f)

        val bevelPx = optics.bevelDp.toPx().coerceAtMost(size.minDimension * 0.52f)
        val refractPx = optics.refractionDp.toPx()
        val blurPx = optics.frostBlurDp.toPx()
        val shadowBlurPx = optics.shadowBlurDp.toPx().coerceAtLeast(1f)
        val shadowOffsetYPx = optics.shadowOffsetYDp.toPx()

        val useBlurMask = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && optics.shadowOpacity > 0.005f
        val shadowPaint = if (useBlurMask) Paint(Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(shadowBlurPx, BlurMaskFilter.Blur.NORMAL)
        } else null
        val causticShadowColor = if (optics.material == LiquidGlassMaterial.TINTED) {
            optics.tint.copy(alpha = (optics.shadowOpacity * 0.9f).coerceAtMost(0.36f))
        } else {
            Color.Black.copy(alpha = optics.shadowOpacity)
        }
        val fallbackShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Fallback brushes for API 27–32 or when no backdrop layer is present
        val rimWidth = min(1.1.dp.toPx(), size.minDimension / 8f)
        val rimInset = rimWidth / 2f
        val rimOutline = shape.createOutline(
            Size((size.width - rimWidth).coerceAtLeast(1f), (size.height - rimWidth).coerceAtLeast(1f)),
            layoutDirection,
            this,
        )
        val rimStroke = Stroke(rimWidth)

        onDrawBehind {
            val press = pressProgress().coerceIn(0f, 1.2f)
            val refrScale = overrideRefractionScale().coerceIn(0f, 2f)
            val frostVal = (overrideFrostMix?.invoke() ?: optics.frostMix).coerceIn(0f, 1f)
            val touch = pointerPosition() ?: Offset(size.width * 0.35f, size.height * 0.25f)

            // 1. Outside-only drop shadow (keeps crystal interior completely clean!)
            if (optics.shadowOpacity > 0.005f) {
                val lift = 1f + press * 0.28f
                drawLiquidOutsideShadow(
                    outline = outline,
                    interiorClip = clipMask,
                    color = causticShadowColor,
                    blurPx = shadowBlurPx,
                    offsetY = shadowOffsetYPx * lift,
                    alphaScale = opacity * (0.95f + press * 0.15f),
                    blurPaint = shadowPaint,
                    fallbackPaint = fallbackShadowPaint,
                )
            }

            // 2. Real AGSL Optical Refraction + RGB Dispersion + Frost Blur Chain (API 33+)
            var drewBackdrop = false
            if (useAgsl && shader != null && lensLayer != null && backdrop != null) {
                val source = backdrop.coordinates.value
                val target = coordinates.value
                if (source != null && target != null && source.isAttached && target.isAttached &&
                    source.findRootCoordinates() === target.findRootCoordinates()
                ) {
                    val start = source.localPositionOf(target, Offset.Zero)
                    val end = source.localPositionOf(target, Offset(size.width, size.height))
                    val sx = (end.x - start.x) / size.width
                    val sy = (end.y - start.y) / size.height
                    if (sx.isFinite() && sy.isFinite() && sx > 0f && sy > 0f) {
                        val effectiveRefract = refractPx * refrScale * (1f + press * 0.32f)
                        val effectiveDisp = optics.dispersion * (1f + press * 0.35f)
                        val effectiveMag = optics.magnification + press * 0.04f
                        val effectiveBlur = if (optics.material == LiquidGlassMaterial.FROSTED) {
                            blurPx * (0.55f + 0.45f * frostVal)
                        } else {
                            blurPx * frostVal
                        }
                        val effect = LiquidGlassOpticalApi33.createEffect(
                            shader = shader,
                            width = size.width,
                            height = size.height,
                            corners = floatArrayOf(tl, tr, br, bl),
                            bevelPx = bevelPx,
                            refractPx = effectiveRefract,
                            magnification = effectiveMag,
                            dispersion = effectiveDisp,
                            tint = optics.tint,
                            tintStrength = optics.tintStrength * (if (optics.material == LiquidGlassMaterial.CLEAR) (0.7f + 0.3f * frostVal) else 1f),
                            frostMix = frostVal,
                            rimIntensity = optics.rimIntensity * (1f + press * 0.25f),
                            topReflection = optics.topReflection,
                            innerShading = optics.innerShading,
                            causticStrength = optics.causticStrength * (1f + press * 0.3f),
                            saturation = optics.saturation,
                            pointer = touch,
                            press = press,
                            dark = dark,
                            opacity = opacity,
                            blurPx = effectiveBlur,
                        )
                        if (effect != null) {
                            lensLayer.renderEffect = effect
                            lensLayer.record {
                                scale(1f / sx, 1f / sy, Offset.Zero) {
                                    translate(-start.x, -start.y) { drawLayer(backdrop.layer) }
                                }
                            }
                            clipPath(clipMask) { drawLayer(lensLayer) }
                            drewBackdrop = true
                        }
                    }
                }
            }

            // 3. High-craft live optical backdrop + bevel refraction for Android 8.0–12L (API 26–32)
            if (!drewBackdrop) {
                val hasLive = if (useCompatBackdrop && optics.material != LiquidGlassMaterial.TINTED) {
                    val effBlur = if (optics.material == LiquidGlassMaterial.FROSTED) {
                        blurPx * (0.45f + 0.45f * frostVal)
                    } else {
                        blurPx * frostVal
                    }
                    drawCompatOpticalRoundRectBackdrop(
                        backdrop = backdrop,
                        lensLayer = lensLayer,
                        surfaceColor = if (dark) Color(0xff101218) else Color(0xfff5f7fb),
                        left = 0f,
                        top = 0f,
                        width = size.width,
                        height = size.height,
                        cornerRadius = max(tl, max(tr, max(br, bl))),
                        dark = dark,
                        blurPx = effBlur,
                        centerMag = 1f + optics.magnification + press * 0.03f,
                        bevelMag = 1.14f + press * 0.04f,
                        bevelPx = min(bevelPx * 0.72f, size.minDimension * 0.24f),
                        press = press,
                        isCard = optics.material == LiquidGlassMaterial.FROSTED,
                        targetCoords = coordinates.value,
                        drawShadowFirst = false,
                    )
                } else false
                drawLiquidGlassFallback(
                    outline = outline,
                    rimOutline = rimOutline,
                    rimInset = rimInset,
                    rimStroke = rimStroke,
                    optics = optics,
                    dark = dark,
                    opacity = opacity,
                    press = press,
                    frostVal = frostVal,
                    touch = touch,
                    hasLiveBackdrop = hasLive,
                )
            }
        }
    }
}

private fun DrawScope.drawLiquidOutsideShadow(
    outline: Outline,
    interiorClip: Path,
    color: Color,
    blurPx: Float,
    offsetY: Float,
    alphaScale: Float,
    blurPaint: Paint?,
    fallbackPaint: Paint,
) {
    val effA = (color.alpha * alphaScale).coerceIn(0f, 1f)
    if (effA <= 0.004f) return
    val rounded = outline as? Outline.Rounded
    clipPath(interiorClip, ClipOp.Difference) {
        if (blurPaint != null && rounded != null) {
            val rr = rounded.roundRect
            val insetX = min(2.dp.toPx(), size.width * 0.04f)
            val topTuck = min(blurPx * 0.45f, size.height * 0.22f)
            val sh = (rr.bottom - (rr.top + topTuck)).coerceAtLeast(2f)
            val r = rr.topLeftCornerRadius.x.coerceAtMost(sh * 0.5f)
            blurPaint.color = color.copy(alpha = effA).toArgb()
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(
                    rr.left + insetX,
                    rr.top + offsetY + topTuck,
                    rr.right - insetX,
                    rr.bottom + offsetY,
                    r,
                    r,
                    blurPaint,
                )
            }
        } else if (rounded != null) {
            val rr = rounded.roundRect
            val r = rr.topLeftCornerRadius.x.coerceAtMost(size.minDimension * 0.5f)
            val spreadMax = blurPx * 0.65f
            drawIntoCanvas { canvas ->
                val steps = 6
                for (step in steps downTo 1) {
                    val t = step.toFloat() / steps.toFloat()
                    val expPx = spreadMax * t
                    val weight = kotlin.math.exp((-t * t * 2.1).toDouble()).toFloat()
                    fallbackPaint.color = color.copy(alpha = (effA * weight * 0.34f).coerceIn(0f, 1f)).toArgb()
                    canvas.nativeCanvas.drawRoundRect(
                        rr.left - expPx * 0.28f,
                        rr.top + offsetY + expPx * 0.12f,
                        rr.right + expPx * 0.28f,
                        rr.bottom + offsetY + expPx * 0.78f,
                        r + expPx * 0.38f,
                        r + expPx * 0.38f,
                        fallbackPaint,
                    )
                }
            }
        } else {
            translate(0f, offsetY) {
                drawOutline(outline, color.copy(alpha = effA * 0.6f))
            }
        }
    }
}

private fun DrawScope.drawLiquidGlassFallback(
    outline: Outline,
    rimOutline: Outline,
    rimInset: Float,
    rimStroke: Stroke,
    optics: LiquidGlassOptics,
    dark: Boolean,
    opacity: Float,
    press: Float,
    frostVal: Float,
    touch: Offset,
    hasLiveBackdrop: Boolean = false,
) {
    val baseFill = when (optics.material) {
        LiquidGlassMaterial.TINTED -> Brush.verticalGradient(
            listOf(
                optics.tint.copy(alpha = (0.86f * opacity).coerceIn(0f, 1f)),
                Color(
                    red = (optics.tint.red * 0.80f).coerceIn(0f, 1f),
                    green = (optics.tint.green * 0.80f).coerceIn(0f, 1f),
                    blue = (optics.tint.blue * 0.84f).coerceIn(0f, 1f),
                    alpha = (0.94f * opacity).coerceIn(0f, 1f),
                ),
            ),
        )
        LiquidGlassMaterial.FROSTED -> {
            val aTop = (if (hasLiveBackdrop) 0.58f else 0.88f) * opacity
            val aBot = (if (hasLiveBackdrop) 0.68f else 0.86f) * opacity
            Brush.verticalGradient(
                if (dark) listOf(Color(0xff222630).copy(alpha = aTop), Color(0xff151820).copy(alpha = aBot))
                else listOf(Color.White.copy(alpha = aTop), Color(0xfff1f4f9).copy(alpha = aBot)),
            )
        }
        LiquidGlassMaterial.CLEAR -> {
            val frostAlpha = ((if (hasLiveBackdrop) 0.06f else 0.14f) + frostVal * 0.52f) * opacity
            Brush.verticalGradient(
                if (dark) listOf(
                    Color.White.copy(alpha = frostAlpha * 0.30f),
                    Color(0xff141822).copy(alpha = ((if (hasLiveBackdrop) 0.16f else 0.48f) + frostVal * 0.34f) * opacity),
                ) else listOf(
                    Color.White.copy(alpha = ((if (hasLiveBackdrop) 0.10f else 0.36f) + frostVal * 0.45f) * opacity),
                    Color(0xffe8edf6).copy(alpha = frostAlpha),
                ),
            )
        }
    }
    drawOutline(outline, baseFill)

    // Overhead dome reflection
    val domeSheen = Brush.radialGradient(
        0f to Color.White.copy(alpha = (optics.topReflection * 1.1f * opacity).coerceIn(0f, 0.7f)),
        0.55f to Color.White.copy(alpha = (optics.topReflection * 0.28f * opacity).coerceIn(0f, 0.3f)),
        1f to Color.Transparent,
        center = Offset(size.width * 0.32f, size.height * 0.06f),
        radius = max(size.width * 0.65f, size.height * 0.9f),
    )
    drawOutline(outline, domeSheen)

    // Subtle lower warm caustic bounce
    val bottomCaustic = Brush.verticalGradient(
        0f to Color.Transparent,
        0.65f to Color.Transparent,
        1f to Color(0xfffff2e4).copy(alpha = (optics.causticStrength * 0.9f * opacity).coerceIn(0f, 0.35f)),
    )
    drawOutline(outline, bottomCaustic)

    // Pointer light on press
    if (press > 0.01f) {
        val touchGlow = Brush.radialGradient(
            0f to Color.White.copy(alpha = (0.38f * press * opacity).coerceIn(0f, 0.55f)),
            0.6f to Color.White.copy(alpha = (0.10f * press * opacity).coerceIn(0f, 0.2f)),
            1f to Color.Transparent,
            center = touch,
            radius = max(size.width, size.height) * 0.55f,
        )
        drawOutline(outline, touchGlow)
    }

    // Studio Fresnel rim with subtle cyan-warm chromatic hint
    val rimBrush = Brush.linearGradient(
        0f to Color.White.copy(alpha = (0.92f * optics.rimIntensity * opacity).coerceIn(0f, 1f)),
        0.24f to Color(0xffdceeff).copy(alpha = (0.54f * optics.rimIntensity * opacity).coerceIn(0f, 1f)),
        0.52f to (if (dark) Color.White.copy(alpha = 0.14f) else Color(0x2818263b)).copy(alpha = 0.24f * opacity),
        0.78f to Color(0xffffeedd).copy(alpha = (0.48f * optics.rimIntensity * opacity).coerceIn(0f, 1f)),
        1f to Color.White.copy(alpha = (0.84f * optics.rimIntensity * opacity).coerceIn(0f, 1f)),
        start = Offset(size.width * 0.08f, 0f),
        end = Offset(size.width * 0.92f, size.height),
    )
    translate(rimInset, rimInset) {
        drawOutline(rimOutline, rimBrush, style = rimStroke)
    }
}

/**
 * AGSL Optical Refraction + RGB Chromatic Dispersion + Bevel Height Field + Studio Fresnel Rim +
 * Warm Bottom Caustic + Pointer Specular Light (API 33+).
 * Faithfully ports the optical model from liquidglass.onemorethink.dev (runtime.ts / engine.ts).
 */
@Keep
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object LiquidGlassOpticalApi33 {
    private const val SHADER = """
        uniform shader backdrop;
        uniform float2 size;
        uniform float4 corners;
        uniform float bevel;
        uniform float refractPx;
        uniform float mag;
        uniform float disp;
        uniform float4 tintColor;
        uniform float tintStrength;
        uniform float frostMix;
        uniform float rimIntensity;
        uniform float topRefl;
        uniform float innerShading;
        uniform float caustic;
        uniform float saturation;
        uniform float2 pointer;
        uniform float press;
        uniform float darkMode;
        uniform float opacity;

        float sdRoundBox4(float2 p, float2 b, float4 r) {
            float cr = p.y < 0.0 ? (p.x < 0.0 ? r.x : r.y) : (p.x < 0.0 ? r.w : r.z);
            float2 q = abs(p) - b + float2(cr);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - cr;
        }

        float bevelHeight(float dist, float bvl) {
            float t = clamp(-dist / max(bvl, 1.0), 0.0, 1.0);
            float flatCurve = pow(max(t, 1e-4), 0.7142857);
            return sqrt(max(1.0 - (1.0 - flatCurve) * (1.0 - flatCurve), 0.0));
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = size * 0.5;
            float2 local = fragCoord - halfSize;
            float dist = sdRoundBox4(local, halfSize, corners);
            float mask = clamp(0.75 - dist, 0.0, 1.0);
            if (mask <= 0.001) return half4(0.0);

            float bvl = min(bevel, min(halfSize.x, halfSize.y) * 0.88);
            float h = bevelHeight(dist, bvl);
            float eps = 1.25;
            float distX = sdRoundBox4(local + float2(eps, 0.0), halfSize, corners);
            float distY = sdRoundBox4(local + float2(0.0, eps), halfSize, corners);
            float2 grad = float2(distX - dist, distY - dist);
            float gLen = length(grad);
            float2 sdfDir = gLen > 1e-4 ? grad / gLen : float2(0.0, -1.0);

            float hx = bevelHeight(distX, bvl);
            float hy = bevelHeight(distY, bvl);
            float3 normal = normalize(float3(-(float2(hx - h, hy - h) / eps) * 14.0, 1.0));
            float depth = clamp(1.0 - h, 0.0, 1.0);
            float edge = smoothstep(bvl * 0.52, 0.0, -dist);

            // Optical refraction with center lens magnification and RGB chromatic dispersion
            float2 refr = -sdfDir * refractPx * pow(max(edge, 1e-4), 1.55);
            float2 magnified = local / (1.0 + mag * h);
            float2 baseSample = halfSize + magnified;

            float dSplit = disp * 0.38;
            float2 pR = clamp(baseSample + refr * (1.0 + dSplit), float2(0.5), size - float2(0.5));
            float2 pG = clamp(baseSample + refr, float2(0.5), size - float2(0.5));
            float2 pB = clamp(baseSample + refr * (1.0 - dSplit), float2(0.5), size - float2(0.5));

            half4 sR = backdrop.eval(pR);
            half4 sG = backdrop.eval(pG);
            half4 sB = backdrop.eval(pB);
            float3 glass = float3(sR.r, sG.g, sB.b);

            // Saturation boost for crisp optical clarity
            float luma = dot(glass, float3(0.2126, 0.7152, 0.0722));
            glass = clamp(mix(float3(luma), glass, saturation), 0.0, 1.0);

            // Top directional specular reflection (matched to liquidglass.onemorethink.dev)
            float nx = local.x / max(halfSize.x, 1.0);
            float ny = local.y / max(halfSize.y, 1.0);
            float topBand = smoothstep(0.68, -0.25, ny) * (1.0 - nx * 0.14);
            glass = mix(glass, float3(1.0), clamp(topBand * topRefl * (darkMode > 0.5 ? 0.24 : 0.42), 0.0, 0.45));

            // Material tint & frosted resting state
            float frostCurve = mix(tintStrength * 0.82, tintStrength * 1.08, pow(max(depth, 1e-4), 1.4));
            glass = mix(glass, tintColor.rgb, clamp(frostCurve + frostMix * 0.28, 0.0, 0.90));

            // Multi-band inner bevel shading for glass thickness
            float up = clamp(-sdfDir.y, 0.0, 1.0);
            float left = clamp(-sdfDir.x, 0.0, 1.0);
            float right = clamp(sdfDir.x, 0.0, 1.0);
            float down = clamp(sdfDir.y, 0.0, 1.0);
            float innerEdge = smoothstep(-bvl * 0.26, -bvl * 0.02, dist);
            float shadeAmt = innerEdge * (up * 0.85 + left * 0.55 + right * 0.25 + down * 0.12) * innerShading;
            glass *= (1.0 - clamp(shadeAmt * (darkMode > 0.5 ? 0.55 : 0.45), 0.0, 0.35));

            // Studio Fresnel rim light with subtle cool-cyan / warm-amber prism tint + pointer drift
            float2 toPointer = pointer - halfSize;
            float2 pDir = length(toPointer) > 1.0 ? normalize(toPointer) : float2(-0.5, -0.86);
            float lightCos = dot(sdfDir, pDir);
            float facing = clamp(lightCos, 0.0, 1.0);
            float away = clamp(-lightCos, 0.0, 1.0);

            float3 rimCol = mix(
                float3(1.0, 1.0, 1.0),
                mix(float3(0.84, 0.92, 1.08), float3(1.12, 0.95, 0.82), smoothstep(0.15, -0.55, nx)),
                down * 0.55
            );
            rimCol = mix(rimCol, float3(0.68, 0.88, 1.08), mix(left, away, 0.35) * 0.32);

            float rimBand = smoothstep(1.85, 0.0, abs(dist + 0.85));
            float dirWeight = mix(
                pow(up, 1.8) * 0.92 + pow(left, 2.0) * 0.56 + pow(right, 2.2) * 0.42 + pow(down, 2.2) * 0.58,
                pow(facing, 2.0) * 0.90 + pow(away, 2.2) * 0.48,
                0.36
            );
            float fresnel = pow(clamp(1.0 - normal.z, 0.0, 1.0), 4.0);
            float rimLight = (rimBand * dirWeight * 0.78 + fresnel * 0.20) * rimIntensity;
            glass += rimCol * rimLight;

            // Delicate outer hairline so light-on-light crystal stays sharply defined
            float outerHairline = smoothstep(1.2, 0.1, -dist) * (1.0 - clamp(rimLight * 1.15, 0.0, 0.85));
            float3 hairlineCol = darkMode > 0.5 ? float3(1.0) : float3(0.10, 0.16, 0.26);
            glass = mix(glass, hairlineCol, outerHairline * (darkMode > 0.5 ? 0.18 : 0.18));

            // Warm internal bottom caustic
            float causticAmt = smoothstep(0.55, 0.96, depth) * down * caustic;
            glass += float3(1.0, 0.94, 0.88) * causticAmt;

            // Fingertip / pointer white specular wash on press
            if (press > 0.005) {
                float pRadius = max(length(size) * 0.48, 24.0);
                float pFalloff = max(1.0 - length(fragCoord - pointer) / pRadius, 0.0);
                glass = mix(glass, float3(1.0), clamp(press * pFalloff * 0.32, 0.0, 0.42));
            }

            float finalAlpha = mask * opacity;
            return half4(clamp(glass, 0.0, 1.0) * finalAlpha, finalAlpha);
        }
    """

    fun createShader(): Shader? = runCatching { RuntimeShader(SHADER) }.getOrNull()

    fun createEffect(
        shader: Shader,
        width: Float,
        height: Float,
        corners: FloatArray,
        bevelPx: Float,
        refractPx: Float,
        magnification: Float,
        dispersion: Float,
        tint: Color,
        tintStrength: Float,
        frostMix: Float,
        rimIntensity: Float,
        topReflection: Float,
        innerShading: Float,
        causticStrength: Float,
        saturation: Float,
        pointer: Offset,
        press: Float,
        dark: Boolean,
        opacity: Float,
        blurPx: Float,
    ) = runCatching {
        shader as RuntimeShader
        shader.setFloatUniform("size", width, height)
        shader.setFloatUniform("corners", corners[0], corners[1], corners[2], corners[3])
        shader.setFloatUniform("bevel", bevelPx)
        shader.setFloatUniform("refractPx", refractPx)
        shader.setFloatUniform("mag", magnification)
        shader.setFloatUniform("disp", dispersion)
        shader.setFloatUniform("tintColor", tint.red, tint.green, tint.blue, tint.alpha)
        shader.setFloatUniform("tintStrength", tintStrength)
        shader.setFloatUniform("frostMix", frostMix)
        shader.setFloatUniform("rimIntensity", rimIntensity)
        shader.setFloatUniform("topRefl", topReflection)
        shader.setFloatUniform("innerShading", innerShading)
        shader.setFloatUniform("caustic", causticStrength)
        shader.setFloatUniform("saturation", saturation)
        shader.setFloatUniform("pointer", pointer.x, pointer.y)
        shader.setFloatUniform("press", press)
        shader.setFloatUniform("darkMode", if (dark) 1f else 0f)
        shader.setFloatUniform("opacity", opacity)

        val refractEffect = RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
        val combined = if (blurPx > 0.8f) {
            val blur = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            RenderEffect.createChainEffect(refractEffect, blur)
        } else {
            refractEffect
        }
        combined.asComposeRenderEffect()
    }.getOrNull()
}

/**
 * AGSL Smooth-Union Gooey Droplet Shader (API 33+) for GlassActionButton (Merge),
 * GlassInput (Type clear droplet), and GlassSearch (Find filter droplets).
 * Computes polynomial smooth minimum (smin) between a rounded capsule body and 1–3 circular droplets!
 */
@Keep
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object LiquidGlassGooeyApi33 {
    private const val SHADER = """
        uniform shader backdrop;
        uniform float2 size;
        uniform float4 bodyRect;     // left, top, right, bottom
        uniform float bodyRadius;
        uniform float4 drop0;        // cx, cy, radius, softness (k)
        uniform float4 drop1;        // cx, cy, radius, softness (k)
        uniform float4 drop2;        // cx, cy, radius, softness (k)
        uniform float refractPx;
        uniform float disp;
        uniform float4 tintColor;
        uniform float tintStrength;
        uniform float rimIntensity;
        uniform float darkMode;
        uniform float press;

        float sdRoundRect(float2 p, float4 rect, float r) {
            float2 c = (rect.xy + rect.zw) * 0.5;
            float2 b = (rect.zw - rect.xy) * 0.5;
            float rr = min(r, min(b.x, b.y));
            float2 q = abs(p - c) - b + float2(rr);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - rr;
        }

        float smin(float a, float b, float k) {
            if (k <= 0.05) return min(a, b);
            float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
            return mix(b, a, h) - k * h * (1.0 - h);
        }

        float sceneSdf(float2 p) {
            float d = sdRoundRect(p, bodyRect, bodyRadius);
            if (drop0.z > 0.5) {
                d = smin(d, length(p - drop0.xy) - drop0.z, drop0.w);
            }
            if (drop1.z > 0.5) {
                d = smin(d, length(p - drop1.xy) - drop1.z, drop1.w);
            }
            if (drop2.z > 0.5) {
                d = smin(d, length(p - drop2.xy) - drop2.z, drop2.w);
            }
            return d;
        }

        half4 main(float2 fragCoord) {
            float d = sceneSdf(fragCoord);
            float mask = clamp(0.8 - d, 0.0, 1.0);
            if (mask <= 0.001) return half4(0.0);

            float eps = 1.25;
            float dx = sceneSdf(fragCoord + float2(eps, 0.0)) - d;
            float dy = sceneSdf(fragCoord + float2(0.0, eps)) - d;
            float2 grad = float2(dx, dy);
            float gLen = length(grad);
            float2 sdfDir = gLen > 1e-4 ? grad / gLen : float2(0.0, -1.0);

            float bvl = max(min(bodyRadius * 0.72, 16.0), 6.0);
            float edge = smoothstep(bvl * 0.55, 0.0, -d);
            float2 refr = -sdfDir * refractPx * pow(max(edge, 1e-4), 1.55);

            float dSplit = disp * 0.38;
            float2 pR = clamp(fragCoord + refr * (1.0 + dSplit), float2(0.5), size - float2(0.5));
            float2 pG = clamp(fragCoord + refr, float2(0.5), size - float2(0.5));
            float2 pB = clamp(fragCoord + refr * (1.0 - dSplit), float2(0.5), size - float2(0.5));

            float3 glass = float3(backdrop.eval(pR).r, backdrop.eval(pG).g, backdrop.eval(pB).b);
            float luma = dot(glass, float3(0.2126, 0.7152, 0.0722));
            glass = clamp(mix(float3(luma), glass, 1.15), 0.0, 1.0);

            // Overhead specular & tint
            float ny = clamp(fragCoord.y / max(size.y, 1.0), 0.0, 1.0);
            glass = mix(glass, float3(1.0), smoothstep(0.65, 0.0, ny) * (darkMode > 0.5 ? 0.09 : 0.16));
            glass = mix(glass, tintColor.rgb, tintStrength);

            // Rim light around unified gooey silhouette (flows seamlessly across the liquid neck!)
            float up = clamp(-sdfDir.y, 0.0, 1.0);
            float down = clamp(sdfDir.y, 0.0, 1.0);
            float left = clamp(-sdfDir.x, 0.0, 1.0);
            float right = clamp(sdfDir.x, 0.0, 1.0);
            float rimBand = smoothstep(1.9, 0.0, abs(d + 0.85));
            float dirWeight = pow(up, 1.8) * 0.90 + pow(left, 2.0) * 0.54 + pow(right, 2.2) * 0.42 + pow(down, 2.2) * 0.58;
            float3 rimCol = mix(float3(1.0), float3(0.84, 0.93, 1.08), left * 0.35);
            float rimLight = rimBand * dirWeight * rimIntensity * 0.80 * (1.0 + press * 0.25);
            glass += rimCol * rimLight;

            float outerHairline = smoothstep(1.3, 0.1, -d) * (1.0 - clamp(rimLight, 0.0, 0.85));
            float3 hairlineCol = darkMode > 0.5 ? float3(1.0) : float3(0.12, 0.18, 0.28);
            glass = mix(glass, hairlineCol, outerHairline * (darkMode > 0.5 ? 0.18 : 0.16));

            // Warm bottom caustic
            glass += float3(1.0, 0.94, 0.88) * smoothstep(bvl * 0.7, 0.0, -d) * down * 0.14;
            if (press > 0.01) glass = mix(glass, float3(1.0), press * 0.14);

            return half4(clamp(glass, 0.0, 1.0) * mask, mask);
        }
    """

    fun createShader(): Shader? = runCatching { RuntimeShader(SHADER) }.getOrNull()

    fun createEffect(
        shader: Shader,
        width: Float,
        height: Float,
        bodyLeft: Float,
        bodyTop: Float,
        bodyRight: Float,
        bodyBottom: Float,
        bodyRadius: Float,
        drop0: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
        drop1: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
        drop2: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
        refractPx: Float,
        dispersion: Float,
        tint: Color,
        tintStrength: Float,
        rimIntensity: Float,
        dark: Boolean,
        press: Float,
        blurPx: Float = 0f,
    ) = runCatching {
        shader as RuntimeShader
        shader.setFloatUniform("size", width, height)
        shader.setFloatUniform("bodyRect", bodyLeft, bodyTop, bodyRight, bodyBottom)
        shader.setFloatUniform("bodyRadius", bodyRadius)
        shader.setFloatUniform("drop0", drop0[0], drop0[1], drop0[2], drop0[3])
        shader.setFloatUniform("drop1", drop1[0], drop1[1], drop1[2], drop1[3])
        shader.setFloatUniform("drop2", drop2[0], drop2[1], drop2[2], drop2[3])
        shader.setFloatUniform("refractPx", refractPx)
        shader.setFloatUniform("disp", dispersion)
        shader.setFloatUniform("tintColor", tint.red, tint.green, tint.blue, tint.alpha)
        shader.setFloatUniform("tintStrength", tintStrength)
        shader.setFloatUniform("rimIntensity", rimIntensity)
        shader.setFloatUniform("darkMode", if (dark) 1f else 0f)
        shader.setFloatUniform("press", press)
        val refract = RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
        val combined = if (blurPx > 0.8f) {
            RenderEffect.createChainEffect(refract, RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP))
        } else {
            refract
        }
        combined.asComposeRenderEffect()
    }.getOrNull()
}
