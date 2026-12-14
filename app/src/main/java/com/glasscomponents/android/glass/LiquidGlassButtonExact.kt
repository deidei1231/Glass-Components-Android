package com.glasscomponents.android.glass

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Exact damped spring integrator ported verbatim from liquidglass.onemorethink.dev/controls/glass/physics.ts.
 * Returns true while still in motion, false once settled.
 */
internal class ExactSpringState(var x: Float = 0f, var v: Float = 0f)

internal fun stepExactSpring(s: ExactSpringState, target: Float, omega: Float, zeta: Float, dt: Float): Boolean {
    val d = s.x - target
    if (zeta > 0.9995f) {
        if (zeta > 1.0005f) {
            val r = sqrt(zeta * zeta - 1f)
            val r1 = -omega * (zeta - r)
            val r2 = -omega * (zeta + r)
            val c1 = (s.v - r2 * d) / (r1 - r2)
            val c2 = d - c1
            val e1 = exp(r1 * dt)
            val e2 = exp(r2 * dt)
            s.x = target + c1 * e1 + c2 * e2
            s.v = c1 * r1 * e1 + c2 * r2 * e2
        } else {
            val b = s.v + omega * d
            val e = exp(-omega * dt)
            s.x = target + (d + b * dt) * e
            s.v = (s.v - omega * b * dt) * e
        }
    } else {
        val wd = omega * sqrt(1f - zeta * zeta)
        val b = (s.v + zeta * omega * d) / wd
        val e = exp(-zeta * omega * dt)
        val cosV = cos(wd * dt)
        val sinV = sin(wd * dt)
        val x = (d * cosV + b * sinV) * e
        s.x = target + x
        s.v = e * wd * (b * cosV - d * sinV) - zeta * omega * x
    }
    val settled = abs(s.x - target) < 0.0008f * max(1f, abs(target)) && abs(s.v) < 0.008f
    if (settled) {
        s.x = target
        s.v = 0f
    }
    return !settled
}

/**
 * Exact size scale from liquidglass.onemorethink.dev/docs/button (sm/md/lg/xl).
 */
internal enum class ExactGlassButtonSize(
    val height: Dp,
    val horizontalPadding: Dp,
    val gap: Dp,
    val fontSizeSp: Float,
    val iconSize: Dp,
) {
    SM(32.dp, 16.dp, 6.dp, 13f, 14.dp),
    MD(40.dp, 20.dp, 8.dp, 14f, 16.dp),
    LG(48.dp, 24.dp, 8.dp, 15f, 18.dp),
    XL(64.dp, 32.dp, 10.dp, 18f, 20.dp),
}

// Exact springs from liquidglass.onemorethink.dev/engine.ts (omega^2 = stiffness)
internal val ExactPressSpring = spring<Float>(dampingRatio = 0.56f, stiffness = 280f)
internal val ExactHoverXSpring = spring<Float>(dampingRatio = 0.42f, stiffness = 289f)
internal val ExactHoverYSpring = spring<Float>(dampingRatio = 0.34f, stiffness = 144f)
internal val ExactPullReleaseSpring = spring<Float>(dampingRatio = 0.42f, stiffness = 240f)
private val ExactLightRiseSpring = spring<Float>(dampingRatio = 0.62f, stiffness = 360f)
private val ExactFadeEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * 1:1 Faithful Android Compose + AGSL port of `GlassButton` from
 * https://liquidglass.onemorethink.dev/docs/button (engine.ts + glass-layer.tsx + glass-button.tsx).
 *
 * iOS 26 Disabled state:
 * - Same real liquid glass rim, 3D bevel depth, shadow, AND identical tactile press / swell / glow / gel-pull
 *   animation under the finger — dressed in cool neutral-grey glass (`#d2d3d7` light / `#3a3b40` dark) with
 *   muted grey icon/label (`#76767c` / `#8e8e93`), and fires NO click callback or haptic action.
 */
@Composable
internal fun ExactLiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    material: LiquidGlassMaterial = LiquidGlassMaterial.CLEAR,
    size: ExactGlassButtonSize = ExactGlassButtonSize.MD,
    tint: Float = 0f,
    tintedColor: Color = Color(0xff0ea5e9),
    tintedContentColor: Color = Color.White,
    cornerRadius: Dp? = null,
    iconRes: Int? = null,
    iconAtEnd: Boolean = false,
    contentDescriptionText: String? = null,
    pull: Boolean = true,
    enabled: Boolean = true,
    label: String? = null,
    clearContentColor: Color? = null,
) {
    val dark = glassIsDark
    val clear = material == LiquidGlassMaterial.CLEAR
    val resolvedTint = resolveGlassTint(tint)
    val surfaceColor = GlassCanvas
    // iOS 26 disabled glass: neutral cool-grey glass body with full bevel & specular rim
    val disabledGlassColor = if (dark) Color(0xff3a3b40) else Color(0xffd2d3d7)
    val glassColor = when {
        !enabled -> disabledGlassColor
        clear -> if (surfaceColor.luminance() > 0.5f) Color.White else Color.Black
        else -> tintedColor
    }
    val fgColor = when {
        !enabled -> if (dark) Color(0xff8e8e93) else Color(0xff75757b)
        clear && clearContentColor != null -> clearContentColor
        clear -> if (glassColor.luminance() > 0.5f) Color(0xff171717) else Color.White
        else -> tintedContentColor
    }

    val scope = rememberCoroutineScope()
    val animate = glassAnimationsEnabled()
    val density = LocalDensity.current
    val vibrate = rememberGlassHaptic()
    val latestClick by rememberUpdatedState(onClick)
    val latestEnabled by rememberUpdatedState(enabled)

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

    fun triggerPressDown(pos: Offset) {
        releaseJob?.cancel()
        glowJob?.cancel()
        downAtMs = android.os.SystemClock.uptimeMillis()
        touchLocal = pos
        lightAnchor = pos
        if (!animate) {
            scope.launch {
                pressAnim.snapTo(1f)
                scaleAnim.snapTo(1.08f)
                glowAmountAnim.snapTo(1f)
                lightAnim.snapTo(1f)
            }
            return
        }
        scope.launch { pressAnim.animateTo(1f, ExactPressSpring) }
        scope.launch { growXAnim.animateTo(1f, ExactHoverXSpring) }
        scope.launch { growYAnim.animateTo(1f, ExactHoverYSpring) }
        scope.launch { scaleAnim.animateTo(1.08f, ExactPressSpring) }
        scope.launch { lightAnim.animateTo(1f, ExactLightRiseSpring) }
        glowJob = scope.launch {
            glowSpreadAnim.snapTo(0f)
            glowAmountAnim.animateTo(1f, tween(85, easing = ExactFadeEasing))
        }
    }

    fun triggerPressRelease(fireClick: Boolean) {
        // Disabled glass plays the exact same tactile press animation, just triggers zero business action!
        if (fireClick && latestEnabled) {
            vibrate()
            latestClick()
        }
        val elapsed = android.os.SystemClock.uptimeMillis() - downAtMs
        val minSwellRemain = (145L - elapsed).coerceAtLeast(0L)
        val minGlowRemain = (200L - elapsed).coerceAtLeast(0L)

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
                launch { lightAnim.animateTo(0f, tween(420, easing = ExactFadeEasing)) }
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
            launch { glowSpreadAnim.animateTo(1f, tween(480, easing = ExactFadeEasing)) }
            glowAmountAnim.animateTo(0f, tween(480, easing = ExactFadeEasing))
        }
    }

    val backdrop = LocalGlassBackdrop.current
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (backdrop != null || !clear || !enabled)
    val useCompatBackdrop = !useAgsl && backdrop != null && clear
    val shader = remember(useAgsl) { if (useAgsl) LiquidGlassExactLensApi33.createShader() else null }
    val lensLayer = if (useAgsl || useCompatBackdrop) rememberGraphicsLayer() else null
    val coordinates = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val iconOnly = label.isNullOrEmpty() && iconRes != null
    val shape = if (iconOnly || cornerRadius == null) CircleShape else RoundedCornerShape(cornerRadius)

    // Identical tactile press + gel-pull gesture for both enabled and disabled iOS 26 glass buttons
    val touchAndPull = Modifier.pointerInput(pull, animate) {
        val maxPull = 14.dp.toPx()
        val scrollHandOffThreshold = 42.dp.toPx()
        val clickSlop = 28.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = down.position
            var movedDist = 0f
            var handedOffToScroll = false
            triggerPressDown(start)
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) {
                    val endPos = change?.position ?: start
                    val insideBounds = endPos.x in -clickSlop..(this.size.width + clickSlop) &&
                        endPos.y in -clickSlop..(this.size.height + clickSlop)
                    val shouldClick = !handedOffToScroll && (insideBounds || movedDist <= clickSlop)
                    if (shouldClick) change?.consume()
                    triggerPressRelease(fireClick = shouldClick)
                    break
                }
                val dx = change.position.x - start.x
                val dy = change.position.y - start.y
                movedDist = max(movedDist, hypot(dx, dy))
                touchLocal = change.position

                if (pull && animate) {
                    if (abs(dy) > scrollHandOffThreshold && abs(dy) > abs(dx) * 1.6f) {
                        handedOffToScroll = true
                        triggerPressRelease(fireClick = false)
                        break
                    }
                    change.consume()
                    val tx = (tanh((dx / (maxPull * 1.85f)).toDouble()) * maxPull).toFloat()
                    val ty = (tanh((dy / (maxPull * 1.85f)).toDouble()) * maxPull).toFloat()
                    scope.launch {
                        pullXAnim.snapTo(tx)
                        pullYAnim.snapTo(ty)
                    }
                }
            }
        }
    }

    Box(
        modifier
            .then(
                if (iconOnly) {
                    Modifier.size(size.height)
                } else {
                    Modifier.height(size.height).widthIn(min = size.height + 16.dp)
                },
            )
            .semantics {
                role = Role.Button
                if (contentDescriptionText != null) contentDescription = contentDescriptionText
                if (!enabled) disabled()
                else onClick(action = {
                    triggerPressDown(Offset(40f, 20f))
                    triggerPressRelease(fireClick = true)
                    true
                })
            }
            .then(touchAndPull)
            .graphicsLayer {
                val s = scaleAnim.value
                val pxVal = pullXAnim.value
                val pyVal = pullYAnim.value
                val pullNormX = abs(pxVal) / max(this.size.width, 44f)
                val pullNormY = abs(pyVal) / max(this.size.height, 36f)
                val stretchX = (1f + pullNormX * 0.24f - pullNormY * 0.11f).coerceIn(0.86f, 1.24f)
                val stretchY = (1f + pullNormY * 0.24f - pullNormX * 0.11f).coerceIn(0.86f, 1.24f)
                val wobbleX = 1f + (growXAnim.value - pressAnim.value) * 0.045f
                val wobbleY = 1f + (growYAnim.value - pressAnim.value) * 0.055f
                scaleX = s * stretchX * wobbleX
                scaleY = s * stretchY * wobbleY
                translationX = pxVal
                translationY = pyVal
            }
            .onGloballyPositioned { coordinates.value = it }
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                if (w <= 2f || h <= 2f) return@drawWithCache onDrawBehind {}
                val padX = ceil(max(12.dp.toPx(), h * 0.42f))
                val padTop = ceil(max(12.dp.toPx(), h * 0.36f))
                val padBottom = ceil(max(20.dp.toPx(), h * 0.88f))
                val canvasW = ceil(w + padX * 2f).toInt().coerceAtLeast(4)
                val canvasH = ceil(h + padTop + padBottom).toInt().coerceAtLeast(4)
                val cornerPx = if (iconOnly || cornerRadius == null) {
                    min(w, h) * 0.5f
                } else {
                    cornerRadius.toPx().coerceAtMost(min(w, h) * 0.5f)
                }
                val densityPx = density.density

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
                        val canSampleBackdrop = clear && src != null && dst != null &&
                            src.isAttached && dst.isAttached &&
                            src.findRootCoordinates() === dst.findRootCoordinates()

                        if (canSampleBackdrop) {
                            val originInSrc = src.localPositionOf(dst, Offset.Zero)
                            val endInSrc = src.localPositionOf(dst, Offset(w, h))
                            val sx = (endInSrc.x - originInSrc.x) / w
                            val sy = (endInSrc.y - originInSrc.y) / h
                            if (sx.isFinite() && sy.isFinite() && sx > 0f && sy > 0f) {
                                // Disabled clear glass still refracts real backdrop through cool frosted grey glass (iOS 26 style)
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
                        val effFrost = if (!enabled) max(resolvedTint, 0.72f) else resolvedTint
                        val hasLiveBackdrop = if (useCompatBackdrop) {
                            drawCompatOpticalRoundRectBackdrop(
                                backdrop = backdrop,
                                lensLayer = lensLayer,
                                surfaceColor = surfaceColor,
                                left = 0f,
                                top = 0f,
                                width = w,
                                height = h,
                                cornerRadius = cornerPx,
                                dark = dark,
                                blurPx = if (effFrost > 0.05f) (2.8.dp.toPx() * effFrost) else 0f,
                                centerMag = 1.05f + 0.04f * pc,
                                bevelMag = 1.18f + 0.06f * pc,
                                bevelPx = min(9.dp.toPx(), min(w, h) * 0.25f),
                                press = pc,
                                targetCoords = coordinates.value,
                                drawShadowFirst = true,
                                shadowAlphaScale = if (!enabled) 0.72f + 0.28f * pc else 0.85f + 0.30f * pc,
                                shadowElevationScale = 1f + pc * 0.16f,
                            )
                        } else false
                        drawCompatLiquidGlassSurface(
                            left = 0f,
                            top = 0f,
                            width = w,
                            height = h,
                            cornerRadius = cornerPx,
                            clear = clear,
                            tintColor = glassColor,
                            frostCover = effFrost,
                            dark = dark,
                            disabled = !enabled,
                            press = pc,
                            glowStrength = glowVal,
                            glowSpread = glowSpread,
                            lightStrength = lightVal,
                            anchor = anchor,
                            hasLiveBackdrop = hasLiveBackdrop,
                            drawShadow = !hasLiveBackdrop,
                        )
                    }
                }
            }
            .clip(shape)
            .padding(horizontal = if (iconOnly) 0.dp else size.horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(size.gap, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconRes != null && !iconAtEnd) {
                Image(
                    painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(size.iconSize),
                    colorFilter = ColorFilter.tint(fgColor),
                )
            }
            if (!label.isNullOrEmpty()) {
                ExactLiquidGlassSwapText(
                    text = label,
                    color = fgColor,
                    fontSizeSp = size.fontSizeSp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (iconRes != null && iconAtEnd) {
                Image(
                    painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(size.iconSize),
                    colorFilter = ColorFilter.tint(fgColor),
                )
            }
        }
    }
}

/**
 * Shared 1:1 AGSL port of `FRAGMENT` from liquidglass.onemorethink.dev (engine.ts + controls/glass/runtime.ts).
 * Reused across GlassButton, GlassTabs (traveling lens), RangeSlider (morphing lens thumb), and Switch (lens knob).
 */
@Keep
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal object LiquidGlassExactLensApi33 {
    private const val SHADER = """
        uniform shader backdrop;
        uniform float2 uSize;
        uniform float2 uCenter;      // in design units
        uniform float2 uHalf;        // in design units
        uniform float uUnit;         // reference height / 120.0
        uniform float uDevicePx;     // 1 physical px in design units (1.0 / uUnit)
        uniform float uRadius;       // corner radius in design units
        uniform float uBevel;        // bevel depth in design units (e.g. 50.4 .. 62.0)
        uniform float uRefract;      // refraction pull in design units (e.g. 6 .. 44)
        uniform float uDisp;         // dispersion strength (0.12 default)
        uniform float uMag;          // center lens magnification (0.0 .. 0.14)
        uniform float uTextured;     // 1.0 = clear refracting glass, 0.0 = tinted solid-core glass
        uniform float uFrost;        // frost cover (0 = pure crystal clear, 1 = resting frosted pill)
        uniform float3 uSurface;     // page surface rgb
        uniform float3 uFrostCenter; // resting frost center color (or disabled grey glass)
        uniform float3 uFrostEdge;   // resting frost edge color
        uniform float2 uLightDir;    // normalized direction toward touch
        uniform float uLightMix;     // 0 at rest, 1 when touched
        uniform float4 uGlow;        // localX, localY, radius, amount (GLOW)
        uniform float4 uLight;       // localX, localY, radius, whiteStrength (LIGHT)
        uniform float uShadow;
        uniform float uShadowSoft;
        uniform float uShadowOffset;
        uniform float uPress;
        uniform float uDisabled;     // 1.0 = iOS 26 cool-grey glass disabled look (keeps full bevel + press glow!)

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

        float heightAt(float2 p) {
            float d = roundRect(p, uHalf, uRadius);
            float t = pow(clamp(-d / max(uBevel, 1.0), 0.0, 1.0), 0.71428571);
            return sqrt(max(1.0 - (1.0 - t) * (1.0 - t), 0.0));
        }

        float3 sampleBackdrop(float2 dPos) {
            float2 px = clamp(dPos * uUnit, float2(0.5), uSize - float2(0.5));
            half4 c = backdrop.eval(px);
            return float3(c.r, c.g, c.b) + (1.0 - float(c.a)) * uSurface;
        }

        half4 main(float2 fragCoord) {
            float2 local = fragCoord / uUnit - uCenter;
            float dist = roundRect(local, uHalf, uRadius);
            float ny = local.y / max(uHalf.y, 1.0);
            float nx = local.x / max(uHalf.x, 1.0);

            // 1. Two-layer outside drop shadow (slightly gentler on disabled grey glass, deepens on press!)
            float shScale = mix(1.0, 0.72 + 0.28 * uPress, uDisabled);
            float vFade = smoothstep(-0.1, 0.9, ny) * 0.92 + 0.08;
            float outside = smoothstep(-4.0, 14.0, dist);
            float nearS = 1.0 - smoothstep(-6.0, uShadowSoft, roundRect(local - float2(0.0, uShadowOffset), uHalf, uRadius));
            float farS = 1.0 - smoothstep(-10.0, uShadowSoft * 1.5, roundRect(local - float2(0.0, uShadowOffset * 1.6), uHalf, uRadius));
            float borderPx = min(min(fragCoord.x, fragCoord.y), min(uSize.x - fragCoord.x, uSize.y - fragCoord.y));
            float sh = clamp((nearS + farS) * uShadow * shScale * vFade * outside, 0.0, 0.85) * smoothstep(0.0, 14.0, borderPx);
            float shA = 1.0 - dim1(1.0 - sh);
            float4 outsideCol = float4(0.0, 0.0, 0.0, shA);

            float aa = max(uDevicePx * 0.85, 0.25);
            float mask = 1.0 - smoothstep(-aa, aa, dist);
            if (mask <= 0.001) {
                return half4(outsideCol);
            }

            // 2. Bevel height field, surface normal, and SDF gradient
            float e = 1.25;
            float h = heightAt(local);
            float2 grad = float2(heightAt(local + float2(e, 0.0)) - h, heightAt(local + float2(0.0, e)) - h) / e;
            float3 normal = normalize(float3(-grad * 42.0, 1.0));
            float depth = clamp(1.0 - h, 0.0, 1.0);
            float edge = 1.0 - smoothstep(0.0, uBevel * 0.35, -dist);
            float2 dGrad = float2(
                roundRect(local + float2(e, 0.0), uHalf, uRadius) - dist,
                roundRect(local + float2(0.0, e), uHalf, uRadius) - dist
            );
            float dLen = length(dGrad);
            float2 dir = dLen > 1e-4 ? dGrad / dLen : float2(0.0, -1.0);

            // 3. Refraction + RGB chromatic dispersion (clear) OR edge-thinned color (tinted / disabled grey)
            float3 glass;
            if (uTextured > 0.5) {
                float2 magnified = local / (1.0 + uMag * h);
                float2 bend = -dir * uRefract * pow(max(edge, 1e-4), 1.6);
                float split = (uDisp + 0.08 * uPress) * 0.35;
                float2 at = uCenter + magnified;
                float rCh = sampleBackdrop(at + bend * (1.0 + split)).r;
                float gCh = sampleBackdrop(at + bend).g;
                float bCh = sampleBackdrop(at + bend * (1.0 - split)).b;
                glass = float3(rCh, gCh, bCh);
            } else {
                glass = mix(uSurface, uFrostCenter, 1.0 - edge * 0.16);
            }

            // 4. Exact topDim cool crystalline absorption
            float top = (1.0 - smoothstep(-0.05, 0.75, ny)) * (1.0 - nx * 0.12) * 0.30 * 0.60 + 0.02;
            glass *= dim3(float3(1.0) - float3(1.0, 1.0, 0.72) * top);

            // 5. Frosted state / iOS 26 grey disabled glass tint
            float3 frostTone = mix(uFrostCenter, uFrostEdge, pow(max(depth, 1e-4), 1.6));
            glass = mix(glass, frostTone, uFrost * uTextured);

            // 6. Exact 3-band inner bevel shading (preserved on disabled iOS 26 glass for authentic 3D bezel!)
            float up = clamp(-dir.y, 0.0, 1.0);
            float right = clamp(dir.x, 0.0, 1.0);
            float left = clamp(-dir.x, 0.0, 1.0);
            float down = clamp(dir.y, 0.0, 1.0);
            float inner = 0.10;
            float innerBand = smoothstep(uBevel * -0.19, uBevel * -0.024, dist);
            glass *= dim1(1.0 - innerBand * (up + left * 0.6 + right * 0.3 + down * 0.15) * inner * 2.2);
            float deepBand = smoothstep(uBevel * -0.73, uBevel * -0.13, dist);
            glass *= dim1(1.0 - deepBand * left * inner * 2.0);
            float hx = (dist + uBevel * 0.45) / max(uBevel * 0.26, 1.0);
            float ring = exp(-hx * hx);
            glass *= dim1(1.0 - ring * (right * 0.9 + up * 0.5 + left * 0.4 + down * 0.3) * inner * 1.5);

            // 7. Studio rim light + crisp outer bezel shine (matches iOS 26 left/right buttons in screenshot!)
            float fresnel = pow(clamp(1.0 - normal.z, 0.0, 1.0), 6.0);
            float rimW = max(uDevicePx * 1.1, 1.0);
            float rimLine = 1.0 - smoothstep(0.0, rimW * 1.6, abs(dist + rimW * 1.8));
            float fall = exp(-(local.y / 30.0) * (local.y / 30.0));
            float studio = right * right * fall * 0.9 + down * down * 0.2 + left * left * 0.55;
            float lightCos = dot(dir, uLightDir);
            float facing = clamp(lightCos, 0.0, 1.0);
            float away = clamp(-lightCos, 0.0, 1.0);
            float aimed = facing * facing * 0.95 + away * away * 0.60;
            float lean = uLightMix * 0.55;
            float rimDir = mix(studio, aimed, lean);
            float front = mix(right, facing, lean);
            float back = mix(left, away, lean);

            float3 rimCol = mix(
                float3(1.0),
                mix(float3(0.82, 0.90, 1.08), float3(1.20, 0.95, 0.78), smoothstep(0.1, -0.5, nx)),
                down * 0.6
            );
            rimCol = mix(rimCol, float3(0.24, 0.68, 1.18), back * 0.65 * uTextured * (1.0 - uDisabled));
            float rimStrength = 0.55 + 0.38 * uPress;
            glass += rimCol * (rimLine * rimDir * rimStrength + fresnel * front * (0.02 + 0.06 * uPress));

            // iOS 26 crisp glass bezel edge (brightest on top-left & bottom-right diagonals, crisp outer ring on disabled!)
            if (uDisabled > 0.5) {
                float outerBezel = 1.0 - smoothstep(0.0, rimW * 1.8, abs(dist + rimW * 1.2));
                float diag = clamp(abs(dir.x + dir.y), 0.0, 1.0);
                glass = mix(glass, float3(1.0), outerBezel * (0.38 + 0.42 * pow(diag, 1.4)));
                float crispBorder = 1.0 - smoothstep(0.0, rimW * 1.1, abs(dist + rimW * 0.5));
                float surfL = dot(uSurface, float3(0.2126, 0.7152, 0.0722));
                glass = mix(glass, surfL > 0.5 ? float3(0.55) : float3(0.75), crispBorder * 0.30);
            }

            // 8. Radiant internal press GLOW (active on disabled too — identical tactile glass response!)
            if (uGlow.w > 0.002) {
                float2 gd = (local - uGlow.xy) / max(uGlow.z, 1.0);
                float glowHere = uGlow.w * exp(-dot(gd, gd));
                float glassL = max(dot(glass, float3(0.2126, 0.7152, 0.0722)), 1e-4);
                glass *= pow(glassL, 1.0 / (1.0 + glowHere)) / glassL;
            }

            // 9. Anchored fingertip white LIGHT
            if (uLight.w > 0.002) {
                float white = uLight.w * max(1.0 - length(local - uLight.xy) / max(uLight.z, 1.0), 0.0);
                glass = mix(glass, float3(1.0), min(white, 1.0));
            }

            // 10. Warm internal bottom caustic
            glass += float3(1.0, 0.92, 0.86) * smoothstep(0.72, 0.98, depth) * down * (0.08 + 0.06 * uPress);

            float4 glassCol = float4(clamp(glass, float3(0.0), float3(1.0)), 1.0);
            float4 outCol = mix(outsideCol, glassCol, mask);
            return half4(outCol);
        }
    """

    fun createShader(): Shader? = runCatching { RuntimeShader(SHADER) }.getOrNull()

    fun createEffect(
        shader: Shader,
        canvasW: Float,
        canvasH: Float,
        centerX: Float,
        centerY: Float,
        halfW: Float,
        halfH: Float,
        cornerPx: Float,
        devicePx: Float,
        press: Float,
        clear: Boolean,
        frostCover: Float,
        surface: Color,
        color: Color,
        frostEdgeColor: Color = color,
        pointerX: Float = centerX,
        pointerY: Float = centerY,
        anchorX: Float = centerX,
        anchorY: Float = centerY,
        glowStrength: Float = 0f,
        glowSpread: Float = 0f,
        lightStrength: Float = 0f,
        dark: Boolean = false,
        disabled: Boolean = false,
        refractOverride: Float? = null,
        bevelOverride: Float? = null,
        dispersion: Float = 0.12f,
        magnification: Float = 0f,
        unitOverride: Float? = null,
    ) = runCatching {
        shader as RuntimeShader
        val hPx = max(halfH * 2f, 2f)
        val unit = unitOverride ?: (hPx / 120f)
        val dPx = 1f / max(unit, 1e-3f)
        val bevel = bevelOverride ?: (50.4f + (62.0f - 50.4f) * press)
        val refract = refractOverride ?: (44.0f + (37.0f - 44.0f) * press)
        val shadow = 0.12f * (0.55f + 0.45f * press) * (if (dark) 1.65f else 1f)
        val shadowSoft = 34.0f * (0.60f + 0.40f * press)
        val shadowOffset = 22.0f * (0.50f + 0.50f * press)

        val localPtrX = (pointerX - centerX) / unit
        val localPtrY = (pointerY - centerY) / unit
        val localAnchorX = (anchorX - centerX) / unit
        val localAnchorY = (anchorY - centerY) / unit
        val aim = atan2(localPtrY, localPtrX)
        val lightDirX = cos(aim)
        val lightDirY = sin(aim)

        val longSide = max(halfW * 2f, hPx)
        val lightRadiusPx = (longSide * 0.9f).coerceIn(36f * devicePx, 180f * devicePx)
        val glowRadiusDesign = (1.65f + 3.0f * glowSpread) * 120f

        shader.setFloatUniform("uSize", canvasW, canvasH)
        shader.setFloatUniform("uCenter", centerX / unit, centerY / unit)
        shader.setFloatUniform("uHalf", halfW / unit, halfH / unit)
        shader.setFloatUniform("uUnit", unit)
        shader.setFloatUniform("uDevicePx", dPx)
        shader.setFloatUniform("uRadius", cornerPx / unit)
        shader.setFloatUniform("uBevel", bevel)
        shader.setFloatUniform("uRefract", refract)
        shader.setFloatUniform("uDisp", dispersion)
        shader.setFloatUniform("uMag", magnification)
        shader.setFloatUniform("uTextured", if (clear) 1f else 0f)
        shader.setFloatUniform("uFrost", frostCover)
        shader.setFloatUniform("uSurface", surface.red, surface.green, surface.blue)
        shader.setFloatUniform("uFrostCenter", color.red, color.green, color.blue)
        shader.setFloatUniform("uFrostEdge", frostEdgeColor.red, frostEdgeColor.green, frostEdgeColor.blue)
        shader.setFloatUniform("uLightDir", lightDirX, lightDirY)
        shader.setFloatUniform("uLightMix", press)
        shader.setFloatUniform("uGlow", localAnchorX, localAnchorY, glowRadiusDesign, glowStrength * 3.55f)
        shader.setFloatUniform("uLight", localAnchorX, localAnchorY, lightRadiusPx / unit, lightStrength)
        shader.setFloatUniform("uShadow", shadow)
        shader.setFloatUniform("uShadowSoft", shadowSoft)
        shader.setFloatUniform("uShadowOffset", shadowOffset)
        shader.setFloatUniform("uPress", press)
        shader.setFloatUniform("uDisabled", if (disabled) 1f else 0f)

        RenderEffect.createRuntimeShaderEffect(shader, "backdrop").asComposeRenderEffect()
    }.getOrNull()
}
