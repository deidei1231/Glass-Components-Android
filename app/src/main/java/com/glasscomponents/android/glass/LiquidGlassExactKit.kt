package com.glasscomponents.android.glass

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =================================================================================================
// 1. GlassTabs — https://liquidglass.onemorethink.dev/docs/tabs (glass-tabs.tsx + glass-lens.tsx)
// =================================================================================================

internal enum class ExactGlassTabsSize(val itemHeight: Dp, val fontSizeSp: Float, val iconSize: Dp) {
    SM(28.dp, 12f, 14.dp),
    MD(32.dp, 13f, 16.dp),
    LG(40.dp, 14f, 16.dp),
}

internal data class ExactGlassTabOption(
    val label: String,
    val iconRes: Int? = null,
)

/**
 * 1:1 port of GlassTabs + GlassLens from liquidglass.onemorethink.dev/docs/tabs:
 * - Concurrent frame-stepped springs (position + lens open/close) so the lens closes IN PARALLEL
 *   as soon as it nears the target tab (~220ms snappy transition, matching the web demo).
 * - Always reads `latestActive` via `rememberUpdatedState` so switching back to any previously
 *   visited tab (including index 0 or initial index) works reliably every time!
 */
@Composable
internal fun ExactLiquidGlassTabs(
    options: List<ExactGlassTabOption>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: ExactGlassTabsSize = ExactGlassTabsSize.MD,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    val dark = glassIsDark
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val vibrate = rememberGlassHaptic()
    val animate = glassAnimationsEnabled()
    val active = selectedIndex.coerceIn(options.indices)
    val latestActive by rememberUpdatedState(active)
    val latestSelect by rememberUpdatedState(onSelect)

    // Frame-stepped spring state mirroring glass-lens.tsx verbatim (pos + open run concurrently!)
    val posSpring = remember { ExactSpringState(active.toFloat(), 0f) }
    val openSpring = remember { ExactSpringState(0f, 0f) }
    var posVal by remember { mutableFloatStateOf(active.toFloat()) }
    var openVal by remember { mutableFloatStateOf(0f) }
    var targetPos by remember { mutableFloatStateOf(active.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    var simJob by remember { mutableStateOf<Job?>(null) }

    fun wakeSim() {
        if (simJob?.isActive == true) return
        simJob = scope.launch {
            var lastNanos = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                lastNanos = now
                if (!animate) {
                    posSpring.x = targetPos
                    posSpring.v = 0f
                    openSpring.x = if (dragging) 1f else 0f
                    openSpring.v = 0f
                    posVal = posSpring.x
                    openVal = openSpring.x
                    break
                }
                val a = if (dragging) {
                    stepExactSpring(posSpring, targetPos, 40f, 0.999f, dt)
                } else {
                    stepExactSpring(posSpring, targetPos, 17f, 0.76f, dt)
                }
                // Close lens IN PARALLEL once within 0.14 tabs of target (exact Switch/GlassLens rule!)
                val travelling = !dragging && abs(posSpring.x - targetPos) > 0.14f
                val b = stepExactSpring(openSpring, if (dragging || travelling) 1f else 0f, 22f, 0.66f, dt)
                posVal = posSpring.x
                openVal = openSpring.x
                if (!a && !b) break
            }
        }
    }

    LaunchedEffect(active) {
        if (!dragging && abs(targetPos - active.toFloat()) > 0.001f) {
            targetPos = active.toFloat()
            wakeSim()
        }
    }

    val showActive by remember { androidx.compose.runtime.derivedStateOf { openVal < .35f } }
    val trackPadding = 4.dp
    val totalHeight = maxOf(size.itemHeight, with(density) { (size.fontSizeSp + 6f).sp.toDp() }) + trackPadding * 2
    val trackColor = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
    val highlightColor = if (dark) Color(0xff404040) else Color.White
    val surfaceColor = GlassCanvas
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val shader = remember(useAgsl) { if (useAgsl) LiquidGlassExactLensApi33.createShader() else null }
    val lensLayer = rememberGraphicsLayer()
    val localBackdrop = rememberGlassBackdrop()

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(totalHeight)
            .pointerInput(options.size, enabled, animate) {
                if (!enabled || options.isEmpty()) return@pointerInput
                val padPx = trackPadding.toPx()
                val innerW = (this.size.width - padPx * 2f).coerceAtLeast(1f)
                val segW = innerW / options.size
                fun indexAt(x: Float): Int = floor(((x - padPx) / segW)).toInt().coerceIn(0, options.lastIndex)
                fun fracAt(x: Float): Float = ((x - padPx - segW * 0.5f) / segW).coerceIn(0f, options.lastIndex.toFloat())

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startIdx = indexAt(startX)
                    val currentActive = latestActive
                    var moved = false
                    var holdOpened = false
                    val holdJob = scope.launch {
                        if (startIdx != currentActive) delay(85L)
                        holdOpened = true
                        dragging = true
                        targetPos = startIdx.toFloat()
                        wakeSim()
                    }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            holdJob.cancel()
                            val endX = change?.position?.x ?: startX
                            val targetIdx = if (moved || holdOpened) {
                                targetPos.roundToInt().coerceIn(0, options.lastIndex)
                            } else {
                                indexAt(endX)
                            }
                            dragging = false
                            targetPos = targetIdx.toFloat()
                            if (targetIdx != latestActive) {
                                vibrate()
                                latestSelect(targetIdx)
                            }
                            wakeSim()
                            break
                        }
                        val dx = change.position.x - startX
                        if (!moved && abs(dx) > 5.dp.toPx()) {
                            moved = true
                            holdJob.cancel()
                            dragging = true
                            wakeSim()
                        }
                        if (moved) {
                            change.consume()
                            targetPos = fracAt(change.position.x)
                            wakeSim()
                        }
                    }
                }
            },
    ) {
        val segWidthDp = (maxWidth - trackPadding * 2) / options.size

        // Captured background: track + resting highlight (fades when moving) + tab labels
        Box(
            Modifier
                .fillMaxSize()
                .glassBackdropSource(localBackdrop)
                .clip(CircleShape)
                .background(trackColor, CircleShape)
                .padding(trackPadding),
        ) {
            val segPx = with(density) { segWidthDp.toPx() }
            Box(Modifier.graphicsLayer {
                translationX = posVal * segPx
                alpha = (1f - openVal * 2.6f).coerceIn(0f, 1f)
                shadowElevation = 1.5.dp.toPx()
                shape = CircleShape
            }.width(segWidthDp).fillMaxHeight().background(highlightColor, CircleShape))
            Row(Modifier.fillMaxSize()) {
                options.forEachIndexed { idx, opt ->
                    val isSelected = idx == active && showActive
                    val fg = when {
                        !enabled -> GlassMuted.copy(alpha = 0.45f)
                        isSelected -> if (dark) Color.White else Color(0xff171717)
                        else -> if (dark) Color(0xffa3a3a3) else Color(0xff737373)
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics {
                                role = Role.Tab
                                selected = idx == active
                            }
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (opt.iconRes != null) {
                            Image(
                                painterResource(opt.iconRes),
                                contentDescription = null,
                                modifier = Modifier.size(size.iconSize),
                                colorFilter = ColorFilter.tint(fg),
                            )
                        }
                        Text(
                            opt.label,
                            color = fg,
                            fontSize = size.fontSizeSp.sp,
                            lineHeight = (size.fontSizeSp + 4f).sp,
                            style = androidx.compose.ui.text.TextStyle(
                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                    androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                    androidx.compose.ui.text.style.LineHeightStyle.Trim.Both,
                                ),
                            ),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Sample the same track and labels for every tab strip.
        Box(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height
                    val padPx = trackPadding.toPx()
                    val segW = ((w - padPx * 2f) / options.size).coerceAtLeast(12f)
                    val segH = (h - padPx * 2f).coerceAtLeast(12f)
                    val extX = ceil(segH * 0.9f)
                    val extTop = ceil(segH * 0.8f)
                    val extBot = ceil(segH * 1.2f)
                    val canvasW = ceil(segW * 1.14f + extX * 2f).toInt().coerceAtLeast(4)
                    val canvasH = ceil(h + extTop + extBot).toInt().coerceAtLeast(4)
                    val dPx = density.density
                    onDrawBehind {
                        val open = openVal.coerceIn(0f, 1.25f)
                        if (open <= 0.015f) return@onDrawBehind
                        val p = open.coerceIn(0f, 1.15f)
                        val lensW = segW * (1f + 0.12f * p)
                        val lensH = segH * (1f + 0.35f * p)
                        val cx = extX + padPx + segW * (posVal + 0.5f)
                        val cy = extTop + h * 0.5f
                        val frost = (1f - p * 1.45f).coerceIn(0f, 1f)
                        val unit = (segH * 1.35f) / 120f

                        var drew = false
                        if (useAgsl && shader != null && lensLayer != null && localBackdrop != null) {
                            val eff = LiquidGlassExactLensApi33.createEffect(
                                shader = shader,
                                canvasW = canvasW.toFloat(),
                                canvasH = canvasH.toFloat(),
                                centerX = canvasW * .5f,
                                centerY = cy,
                                halfW = lensW * 0.5f,
                                halfH = lensH * 0.5f,
                                cornerPx = lensH * 0.5f,
                                devicePx = dPx,
                                press = p.coerceIn(0f, 1f),
                                clear = true,
                                frostCover = frost,
                                surface = surfaceColor,
                                color = highlightColor,
                                frostEdgeColor = if (dark) Color(0xff2e2e32) else Color(0xffe9ebef),
                                dark = dark,
                                refractOverride = 22f * p.coerceIn(0.2f, 1.15f),
                                bevelOverride = 56f,
                                dispersion = 0.08f,
                                magnification = 0.08f * p.coerceIn(0f, 1f),
                                unitOverride = unit,
                            )
                            if (eff != null) {
                                lensLayer.renderEffect = eff
                                val originX = cx - extX - canvasW * .5f
                                lensLayer.record(IntSize(canvasW, canvasH)) {
                                    drawRect(surfaceColor)
                                    translate(-originX, extTop) { drawLayer(localBackdrop.layer) }
                                }
                                translate(originX, -extTop) { drawLayer(lensLayer) }
                                drew = true
                            }
                        }
                        if (!drew) {
                            val left = cx - extX - lensW * 0.5f
                            val top = cy - extTop - lensH * 0.5f
                            val r = lensH * 0.5f
                            val pc = p.coerceIn(0f, 1f)
                            val hasLive = drawCompatOpticalRoundRectBackdrop(
                                backdrop = localBackdrop,
                                lensLayer = lensLayer,
                                surfaceColor = surfaceColor,
                                left = left,
                                top = top,
                                width = lensW,
                                height = lensH,
                                cornerRadius = r,
                                dark = dark,
                                blurPx = 0f,
                                centerMag = 1f + 0.08f * pc,
                                bevelMag = 1.18f + 0.06f * pc,
                                bevelPx = min(8.dp.toPx(), lensH * 0.25f),
                                press = pc,
                                isLocalBackdrop = true,
                                drawShadowFirst = true,
                                shadowAlphaScale = .85f * p.coerceIn(.2f, 1f),
                                shadowElevationScale = .95f,
                            )
                            drawCompatLiquidGlassSurface(
                                left = left,
                                top = top,
                                width = lensW,
                                height = lensH,
                                cornerRadius = r,
                                clear = true,
                                tintColor = highlightColor,
                                frostCover = frost,
                                dark = dark,
                                press = p.coerceIn(0f, 1f),
                                hasLiveBackdrop = hasLive,
                                drawShadow = !hasLive,
                                shadowElevationScale = 0.95f,
                            )
                        }
                    }
                },
        )
    }
}

// =================================================================================================
// 2. GlassCard — https://liquidglass.onemorethink.dev/docs/card (glass-card.tsx + Glisse bevel)
// =================================================================================================

/**
 * 1:1 Optical Translucent Liquid Glass Card:
 * - Padded GraphicsLayer backdrop capture so rim refraction pulls REAL surrounding colors & shapes
 *   inward around all 4 rounded corners with zero edge-clamping!
 * - Real quarter-circle thick glass bevel refraction (`1 - sqrt((2 - x) * x)`) + smooth 5-tap RGB
 *   chromatic prism dispersion + chained Gaussian frost blur (`blur = 4dp` default, `0dp` crystal clear)
 *   + 1.5x vibrancy saturation + translucent glass tint (`0.32` light / `0.36` dark) so vivid colors
 *   and motion shine cleanly through!
 * - Crisp iOS 26 / Glisse diagonal bezel specular shine (`abs(dir.x + dir.y)`), subtle 3D inner
 *   bevel depth, and two-layer soft drop shadow!
 */
@Composable
internal fun ExactLiquidGlassCard(
    modifier: Modifier = Modifier,
    material: LiquidGlassMaterial = LiquidGlassMaterial.CLEAR,
    tint: Float? = null,
    blur: Dp = 2.5.dp,
    cornerRadius: Dp = 28.dp,
    tintedColor: Color = Color(0xff0ea5e9),
    contentPadding: PaddingValues = PaddingValues(20.dp),
    liveTick: (() -> Float)? = null,
    compactShadow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = glassIsDark
    val clear = material == LiquidGlassMaterial.CLEAR
    // Default crystal translucent glass so full-bleed colors & motion refract vividly across all 4 edges!
    val effectiveTint = resolveGlassTint(tint ?: if (dark) 0.28f else 0.20f).coerceIn(0f, 0.92f)
    val tintColor = if (clear) {
        if (dark) Color(0xff1c1e26) else Color.White
    } else {
        tintedColor
    }
    val shape = RoundedCornerShape(cornerRadius)
    val backdrop = LocalGlassBackdrop.current
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backdrop != null && clear
    val useCompatBackdrop = !useAgsl && backdrop != null && clear
    val shader = remember(useAgsl) { if (useAgsl) LiquidGlassCardExactApi33.createShader() else null }
    val cardLayer = if (useAgsl || useCompatBackdrop) rememberGraphicsLayer() else null
    val coords = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val surfaceColor = GlassCanvas
    val density = LocalDensity.current

    Column(
        modifier.then(if (compactShadow) Modifier.graphicsLayer {
            this.shape = shape
            shadowElevation = 3.dp.toPx()
        } else Modifier)
            .onGloballyPositioned { coords.value = it }
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                if (w <= 2f || h <= 2f) return@drawWithCache onDrawBehind {}
                val outline = shape.createOutline(this.size, layoutDirection, this)
                val maskPath = outlineToPath(outline)
                val rPx = cornerRadius.toPx().coerceAtMost(min(w, h) * 0.5f)
                val blurPx = blur.toPx().coerceAtLeast(0f)
                val bevelPx = min(30.dp.toPx(), min(w, h) * 0.38f)
                val pullPx = min(34.dp.toPx(), bevelPx * 1.30f)
                // Pad capture region outside card edges so rim refraction samples real surrounding pixels!
                val pad = ceil(max(28.dp.toPx(), pullPx + 4f))
                val canvasW = ceil(w + pad * 2f).toInt().coerceAtLeast(4)
                val canvasH = ceil(h + pad * 2f).toInt().coerceAtLeast(4)

                val useBlurShadow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                val nearPaint = if (useBlurShadow) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.Black.copy(alpha = if (dark) 0.34f else 0.11f).toArgb()
                    maskFilter = BlurMaskFilter(16.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                } else null
                val farPaint = if (useBlurShadow) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f).toArgb()
                    maskFilter = BlurMaskFilter(28.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                } else null
                val nearDy = 8.dp.toPx()
                val farDy = 16.dp.toPx()

                onDrawBehind {
                    // When an animated backdrop moves behind the card, reading liveTick here repaints on every frame without recomposition.
                    liveTick?.invoke()
                    // Two-layer soft drop shadow strictly outside the transparent card interior (API 26–34+)
                    if (!compactShadow && nearPaint != null && farPaint != null) {
                        clipPath(maskPath, ClipOp.Difference) {
                            drawIntoCanvas { c ->
                                c.nativeCanvas.drawRoundRect(2f, farDy, w - 2f, h + farDy, rPx, rPx, farPaint)
                                c.nativeCanvas.drawRoundRect(1f, nearDy, w - 1f, h + nearDy, rPx, rPx, nearPaint)
                            }
                        }
                    } else if (!compactShadow) {
                        drawCompatOutsideRoundRectShadow(
                            left = 0f,
                            top = 0f,
                            width = w,
                            height = h,
                            cornerRadius = rPx,
                            dark = dark,
                            alphaScale = 1.0f,
                            elevationScale = 1.25f,
                        )
                    }

                    var drew = false
                    if (useAgsl && shader != null && cardLayer != null) {
                        val src = backdrop.coordinates.value
                        val dst = coords.value
                        if (src != null && dst != null && src.isAttached && dst.isAttached &&
                            src.findRootCoordinates() === dst.findRootCoordinates()
                        ) {
                            val start = src.localPositionOf(dst, Offset.Zero)
                            val end = src.localPositionOf(dst, Offset(w, h))
                            val sx = (end.x - start.x) / w
                            val sy = (end.y - start.y) / h
                            if (sx.isFinite() && sy.isFinite() && sx > 0f && sy > 0f) {
                                val eff = LiquidGlassCardExactApi33.createEffect(
                                    shader = shader,
                                    canvasW = canvasW.toFloat(),
                                    canvasH = canvasH.toFloat(),
                                    cardW = w,
                                    cardH = h,
                                    pad = pad,
                                    cornerPx = rPx,
                                    bevelPx = bevelPx,
                                    pullPx = pullPx,
                                    tintColor = tintColor,
                                    tintCover = effectiveTint,
                                    surface = surfaceColor,
                                    dark = dark,
                                    density = density.density,
                                    blurPx = blurPx,
                                )
                                if (eff != null) {
                                    cardLayer.renderEffect = eff
                                    cardLayer.record(IntSize(canvasW, canvasH)) {
                                        drawRect(surfaceColor)
                                        translate(pad, pad) {
                                            scale(1f / sx, 1f / sy, Offset.Zero) {
                                                translate(-start.x, -start.y) { drawLayer(backdrop.layer) }
                                            }
                                        }
                                    }
                                    clipPath(maskPath) {
                                        translate(-pad, -pad) { drawLayer(cardLayer) }
                                    }
                                    drew = true
                                }
                            }
                        }
                    }

                    if (!drew) {
                        val hasLiveBackdrop = if (useCompatBackdrop) {
                            drawCompatOpticalRoundRectBackdrop(
                                backdrop = backdrop,
                                lensLayer = cardLayer,
                                surfaceColor = surfaceColor,
                                left = 0f,
                                top = 0f,
                                width = w,
                                height = h,
                                cornerRadius = rPx,
                                dark = dark,
                                blurPx = blurPx.coerceAtLeast(if (effectiveTint > 0.15f) 2.5.dp.toPx() else 0f),
                                centerMag = 1.038f,
                                bevelMag = 1.15f,
                                bevelPx = min(14.dp.toPx(), min(w, h) * 0.22f),
                                isCard = true,
                                targetCoords = coords.value,
                                drawShadowFirst = false,
                            )
                        } else false
                        drawCompatLiquidGlassSurface(
                            left = 0f,
                            top = 0f,
                            width = w,
                            height = h,
                            cornerRadius = rPx,
                            clear = clear,
                            tintColor = tintColor,
                            frostCover = effectiveTint,
                            dark = dark,
                            hasLiveBackdrop = hasLiveBackdrop,
                            isCard = true,
                            drawShadow = false,
                        )
                    }
                }
            }
            .clip(shape)
            .padding(contentPadding),
        content = content,
    )
}

@Keep
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object LiquidGlassCardExactApi33 {
    // Glisse optical bezel refraction (1 - sqrt((2-x)*x)) + 5-tap smooth RGB prism dispersion +
    // topDim glass depth + 1.5x saturation + diagonal bezel specular shine (abs(dir.x + dir.y))!
    private const val SHADER = """
        uniform shader backdrop;
        uniform float2 uCanvas;
        uniform float2 uCardSize;
        uniform float uPad;
        uniform float uRadius;
        uniform float uBevel;
        uniform float uPull;
        uniform float3 uTintColor;
        uniform float uTintCover;
        uniform float3 uSurface;
        uniform float uDark;
        uniform float uDensity;

        float roundRect(float2 p, float2 b, float r) {
            float2 q = abs(p) - b + float2(r);
            return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        float3 evalBg(float2 pt) {
            float2 c = clamp(pt, float2(0.5), uCanvas - float2(0.5));
            half4 s = backdrop.eval(c);
            return float3(s.r, s.g, s.b) + (1.0 - float(s.a)) * uSurface;
        }

        half4 main(float2 fragCoord) {
            float2 halfSize = uCardSize * 0.5;
            float2 center = float2(uPad) + halfSize;
            float2 local = fragCoord - center;
            float d = roundRect(local, halfSize, uRadius);
            float mask = clamp(0.8 - d, 0.0, 1.0);
            if (mask <= 0.001) return half4(0.0);

            // Smooth rounded-field direction so corners bend gracefully without diagonal kinks
            float fieldR = max(uRadius, uBevel);
            float eps = 1.5;
            float fd = roundRect(local, halfSize, fieldR);
            float2 fGrad = float2(
                roundRect(local + float2(eps, 0.0), halfSize, fieldR) - fd,
                roundRect(local + float2(0.0, eps), halfSize, fieldR) - fd
            );
            float fgLen = length(fGrad);
            float2 way = fgLen > 1e-4 ? fGrad / fgLen : float2(0.0, -1.0);

            // Exact Glisse quarter-circle bevel refraction curve: 1 - sqrt((2 - x) * x)
            float x = clamp(-d / max(uBevel, 1.0), 0.0, 1.0);
            float curve = 1.0 - sqrt(max((2.0 - x) * x, 0.0));
            float pull = uPull * curve;
            // Subtle center zoom (1.035x) + strong inward rim refraction across all 4 edges & corners!
            float2 base = center + local / 1.035 - way * pull;
            float2 spread = way * pull * 0.20;

            // Smooth 5-tap chromatic dispersion along the glass bevel prism
            float3 s0 = evalBg(base + spread);
            float3 s1 = evalBg(base + spread * 0.5);
            float3 s2 = evalBg(base);
            float3 s3 = evalBg(base - spread * 0.5);
            float3 s4 = evalBg(base - spread);
            float3 glass = float3(
                s0.r * 0.55 + s1.r * 0.35 + s2.r * 0.10,
                s1.g * 0.20 + s2.g * 0.60 + s3.g * 0.20,
                s2.b * 0.10 + s3.b * 0.35 + s4.b * 0.55
            );

            // Vivid 1.55x optical saturation
            float luma = dot(glass, float3(0.2126, 0.7152, 0.0722));
            glass = clamp(mix(float3(luma), glass, 1.55), 0.0, 1.0);

            // Uniform crystal-translucent tint — clearer along the optical bevel so rim refraction pops on all 4 sides!
            float rimClear = mix(1.0, 0.45, curve);
            glass = mix(glass, uTintColor, clamp(uTintCover * rimClear, 0.0, 0.90));

            // Delicate overhead sheen (kept subtle so top half stays as transparent as center & bottom!)
            float ny = local.y / max(halfSize.y, 1.0);
            float topRefl = smoothstep(0.45, -0.95, ny) * (uDark > 0.5 ? 0.05 : 0.06);
            glass = mix(glass, float3(1.0), topRefl);
            float innerShade = smoothstep(-uBevel * 0.35, -uBevel * 0.03, d) * (clamp(-way.y, 0.0, 1.0) * 0.6 + clamp(-way.x, 0.0, 1.0) * 0.4);
            glass *= (1.0 - innerShade * (uDark > 0.5 ? 0.14 : 0.07));

            // Exact Glisse / iOS 26 diagonal bezel shine: brightest on top-left & bottom-right edges!
            float2 dGrad = float2(
                roundRect(local + float2(eps, 0.0), halfSize, uRadius) - d,
                roundRect(local + float2(0.0, eps), halfSize, uRadius) - d
            );
            float dLen = length(dGrad);
            float2 dir = dLen > 1e-4 ? dGrad / dLen : way;
            float toLight = abs(dir.x + dir.y);
            float shineWidth = 1.65 * uDensity * sqrt(max(1.0, toLight));
            float along = max(-d, 0.0) / max(shineWidth, 1.0);
            if (along < 1.0) {
                float shine = (uDark > 0.5 ? 0.68 : 0.88) * pow(max(min(1.0, toLight), 1e-4), 1.35) * (1.0 - pow(max(along, 1e-4), 1.5));
                glass = mix(glass, float3(1.0), clamp(shine, 0.0, 0.92));
            }
            // Delicate continuous glass edge hairline
            float edgeLine = smoothstep(1.3 * uDensity, 0.0, -d);
            float3 edgeCol = uDark > 0.5 ? float3(1.0) : float3(0.95, 0.97, 1.0);
            glass = mix(glass, edgeCol, edgeLine * (uDark > 0.5 ? 0.26 : 0.42));

            return half4(clamp(glass, float3(0.0), float3(1.0)) * mask, mask);
        }
    """

    fun createShader(): Shader? = runCatching { RuntimeShader(SHADER) }.getOrNull()

    fun createEffect(
        shader: Shader,
        canvasW: Float,
        canvasH: Float,
        cardW: Float,
        cardH: Float,
        pad: Float,
        cornerPx: Float,
        bevelPx: Float,
        pullPx: Float,
        tintColor: Color,
        tintCover: Float,
        surface: Color,
        dark: Boolean,
        density: Float,
        blurPx: Float,
    ) = runCatching {
        shader as RuntimeShader
        shader.setFloatUniform("uCanvas", canvasW, canvasH)
        shader.setFloatUniform("uCardSize", cardW, cardH)
        shader.setFloatUniform("uPad", pad)
        shader.setFloatUniform("uRadius", cornerPx)
        shader.setFloatUniform("uBevel", bevelPx)
        shader.setFloatUniform("uPull", pullPx)
        shader.setFloatUniform("uTintColor", tintColor.red, tintColor.green, tintColor.blue)
        shader.setFloatUniform("uTintCover", tintCover)
        shader.setFloatUniform("uSurface", surface.red, surface.green, surface.blue)
        shader.setFloatUniform("uDark", if (dark) 1f else 0f)
        shader.setFloatUniform("uDensity", density)
        val cardEff = RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
        val combined = if (blurPx > 0.6f) {
            RenderEffect.createChainEffect(cardEff, RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP))
        } else {
            cardEff
        }
        combined.asComposeRenderEffect()
    }.getOrNull()
}

// =================================================================================================
// 3. RangeSlider — https://liquidglass.onemorethink.dev/docs/slider (controls/RangeSlider.tsx)
// =================================================================================================

@Composable
internal fun ExactLiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    accent: Color = Color(0xff3291ff),
    enabled: Boolean = true,
) {
    val dark = glassIsDark
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val animate = glassAnimationsEnabled()
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-4f)
    val norm = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val latestChange by rememberUpdatedState(onValueChange)

    val pressAnim = remember { Animatable(0f) }

    val surfaceColor = GlassCanvas
    val trackColor = if (dark) Color(0xff34353b) else Color(0xffc6c5c9)
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val shader = remember(useAgsl) { if (useAgsl) LiquidGlassExactLensApi33.createShader() else null }
    val lensLayer = rememberGraphicsLayer()
    val localBackdrop = rememberGlassBackdrop()

    val restW = 34.dp
    val restH = 22.dp
    val lensW = 60.dp
    val lensH = 36.dp
    val trackH = 8.dp
    val outerHeight = 52.dp

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(outerHeight)
            .pointerInput(enabled, valueRange, animate) {
                if (!enabled) return@pointerInput
                val endPad = (lensW * 0.5f).toPx()
                val usableW = (this.size.width - endPad * 2f).coerceAtLeast(1f)
                fun update(x: Float) {
                    val f = ((x - endPad) / usableW).coerceIn(0f, 1f)
                    latestChange(valueRange.start + f * span)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    update(down.position.x)
                    if (animate) scope.launch { pressAnim.animateTo(1f, ExactPressSpring) }
                    else scope.launch { pressAnim.snapTo(1f) }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            if (animate) scope.launch { pressAnim.animateTo(0f, ExactPressSpring) }
                            else scope.launch { pressAnim.snapTo(0f) }
                            break
                        }
                        change.consume()
                        update(change.position.x)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .glassBackdropSource(localBackdrop),
        ) {
            val padX = (lensW * 0.5f).toPx()
            val tLen = (size.width - padX * 2f).coerceAtLeast(1f)
            val tH = trackH.toPx()
            val top = (size.height - tH) * 0.5f
            val r = CornerRadius(tH * 0.5f, tH * 0.5f)
            drawRoundRect(trackColor, Offset(padX, top), Size(tLen, tH), r)
            val fillW = tLen * norm
            if (fillW > 0.5f) {
                val effAccent = if (enabled) accent else Color(0xff9ca3af)
                drawRoundRect(effAccent, Offset(padX, top), Size(fillW, tH), r)
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height
                    val padX = (lensW * 0.5f).toPx()
                    val tLen = (w - padX * 2f).coerceAtLeast(1f)
                    val extTop = ceil(16.dp.toPx())
                    val extBot = ceil(28.dp.toPx())
                    val canvasW = ceil(w).toInt().coerceAtLeast(4)
                    val canvasH = ceil(h + extTop + extBot).toInt().coerceAtLeast(4)
                    val dPx = density.density
                    val restWPx = restW.toPx()
                    val restHPx = restH.toPx()
                    val lensWPx = lensW.toPx()
                    val lensHPx = lensH.toPx()
                    val unit = lensHPx / 120f

                    onDrawBehind {
                        val p = pressAnim.value.coerceIn(-0.12f, 1.15f)
                        val pc = p.coerceIn(0f, 1f)
                        val curW = restWPx + (lensWPx - restWPx) * p
                        val curH = restHPx + (lensHPx - restHPx) * p
                        val cx = padX + tLen * norm
                        val cy = extTop + h * 0.5f
                        val frost = (1f - pc * 1.18f).coerceIn(0f, 1f)
                        val refract = 6f + (37f - 6f) * pc
                        val bevel = 32f + (62f - 32f) * pc

                        var drew = false
                        if (useAgsl && shader != null && lensLayer != null && localBackdrop != null) {
                            val eff = LiquidGlassExactLensApi33.createEffect(
                                shader = shader,
                                canvasW = canvasW.toFloat(),
                                canvasH = canvasH.toFloat(),
                                centerX = cx,
                                centerY = cy,
                                halfW = curW * 0.5f,
                                halfH = curH * 0.5f,
                                cornerPx = curH * 0.5f,
                                devicePx = dPx,
                                press = pc,
                                clear = true,
                                frostCover = frost,
                                surface = surfaceColor,
                                color = Color.White,
                                frostEdgeColor = Color(0xffe9ebef),
                                dark = dark,
                                disabled = !enabled,
                                refractOverride = refract,
                                bevelOverride = bevel,
                                dispersion = 0.14f,
                                magnification = 0.08f * pc,
                                unitOverride = unit,
                            )
                            if (eff != null) {
                                lensLayer.renderEffect = eff
                                lensLayer.record(IntSize(canvasW, canvasH)) {
                                    drawRect(surfaceColor)
                                    translate(0f, extTop) { drawLayer(localBackdrop.layer) }
                                }
                                translate(0f, -extTop) { drawLayer(lensLayer) }
                                drew = true
                            }
                        }
                        if (!drew) {
                            val left = cx - curW * 0.5f
                            val top = h * 0.5f - curH * 0.5f
                            val r = curH * 0.5f
                            val hasLive = if (pc > 0.04f) {
                                drawCompatOpticalRoundRectBackdrop(
                                    backdrop = localBackdrop,
                                    lensLayer = lensLayer,
                                    surfaceColor = surfaceColor,
                                    left = left,
                                    top = top,
                                    width = curW,
                                    height = curH,
                                    cornerRadius = r,
                                    dark = dark,
                                    blurPx = 0f,
                                    centerMag = 1f + 0.09f * pc,
                                    bevelMag = 1.18f + 0.07f * pc,
                                    bevelPx = min(7.dp.toPx(), curH * 0.26f),
                                    press = pc,
                                    isLocalBackdrop = true,
                                    drawShadowFirst = true,
                                    shadowAlphaScale = 0.75f + 0.25f * pc,
                                    shadowElevationScale = 0.85f + 0.20f * pc,
                                )
                            } else false
                            drawCompatLiquidGlassSurface(
                                left = left,
                                top = top,
                                width = curW,
                                height = curH,
                                cornerRadius = r,
                                clear = true,
                                tintColor = Color.White,
                                frostCover = frost,
                                dark = dark,
                                disabled = !enabled,
                                press = pc,
                                hasLiveBackdrop = hasLive,
                                drawShadow = !hasLive,
                                shadowElevationScale = 0.85f,
                            )
                        }
                    }
                },
        )
    }
}

// =================================================================================================
// 4. Switch — https://liquidglass.onemorethink.dev/docs/switch (controls/Switch.tsx)
// =================================================================================================

internal enum class ExactGlassSwitchSize(val height: Dp) {
    SM(22.dp),
    MD(28.dp),
    LG(36.dp),
}

/**
 * 1:1 port of Switch from liquidglass.onemorethink.dev/docs/switch:
 * - Concurrent frame-stepped springs (posSpring + pressSpring) verbatim from Switch.tsx:
 *   `travelling = !dragging && abs(pos - target) > 0.10`
 *   So the swollen clear lens immediately begins closing back into the crisp white pill IN PARALLEL
 *   right as it reaches the end of the track (~210ms snappy toggle!).
 */
@Composable
internal fun ExactLiquidGlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    size: ExactGlassSwitchSize = ExactGlassSwitchSize.MD,
    accent: Color = Color(0xff3291ff),
    enabled: Boolean = true,
) {
    val dark = glassIsDark
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val vibrate = rememberGlassHaptic()
    val animate = glassAnimationsEnabled()
    val latestChecked by rememberUpdatedState(checked)
    val latestChange by rememberUpdatedState(onCheckedChange)

    val posSpring = remember { ExactSpringState(if (checked) 1f else 0f, 0f) }
    val pressSpring = remember { ExactSpringState(0f, 0f) }
    var posVal by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    var pressVal by remember { mutableFloatStateOf(0f) }
    var targetPos by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    var dragging by remember { mutableStateOf(false) }
    var simJob by remember { mutableStateOf<Job?>(null) }

    fun wakeSim() {
        if (simJob?.isActive == true) return
        simJob = scope.launch {
            var lastNanos = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                lastNanos = now
                if (!animate) {
                    posSpring.x = targetPos
                    posSpring.v = 0f
                    pressSpring.x = if (dragging) 1f else 0f
                    pressSpring.v = 0f
                    posVal = posSpring.x
                    pressVal = pressSpring.x
                    break
                }
                val a = if (dragging) {
                    stepExactSpring(posSpring, targetPos, 40f, 1f, dt)
                } else {
                    stepExactSpring(posSpring, targetPos, 18f, 0.72f, dt)
                }
                val travelling = !dragging && abs(posSpring.x - targetPos) > 0.10f
                val b = stepExactSpring(pressSpring, if (dragging || travelling) 1f else 0f, 22f, 0.64f, dt)
                posVal = posSpring.x
                pressVal = pressSpring.x
                if (!dragging && !a && !b) break
            }
        }
    }

    LaunchedEffect(checked) {
        if (!dragging) {
            val t = if (checked) 1f else 0f
            if (abs(targetPos - t) > 0.001f) {
                targetPos = t
                wakeSim()
            }
        }
    }

    val trackH = size.height
    val trackW = trackH * (137f / 60f)
    val knobH = trackH * (51f / 60f)
    val knobW = trackH * (81f / 60f)
    val pad = (trackH - knobH) * 0.5f
    val travel = trackW - knobW - pad * 2

    val surfaceColor = GlassCanvas
    val trackOff = if (dark) Color(0xff34353b) else Color(0xffc6c5c9)
    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val shader = remember(useAgsl) { if (useAgsl) LiquidGlassExactLensApi33.createShader() else null }
    val lensLayer = rememberGraphicsLayer()
    val localBackdrop = rememberGlassBackdrop()

    val marginX = trackH * 0.75f
    val marginTop = trackH * 0.55f
    val marginBot = trackH * 0.95f

    Box(
        modifier
            .size(trackW, trackH)
            .semantics { role = Role.Switch }
            .pointerInput(enabled, animate) {
                if (!enabled) return@pointerInput
                val travelPx = travel.toPx().coerceAtLeast(1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startChecked = latestChecked
                    val startPos = if (startChecked) 1f else 0f
                    var moved = false
                    var lastX = startX
                    var lastT = down.uptimeMillis
                    var velocityPxMs = 0f
                    dragging = true
                    targetPos = startPos
                    wakeSim()
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            dragging = false
                            val next = when {
                                !moved -> !startChecked
                                abs(velocityPxMs) >= 0.11f -> velocityPxMs > 0f
                                else -> targetPos > 0.5f
                            }
                            targetPos = if (next) 1f else 0f
                            if (next != latestChecked) {
                                vibrate()
                                latestChange(next)
                            }
                            wakeSim()
                            break
                        }
                        val dx = change.position.x - startX
                        if (!moved && abs(dx) > 3.dp.toPx()) moved = true
                        if (moved) {
                            change.consume()
                            val dt = (change.uptimeMillis - lastT).coerceAtLeast(1L)
                            velocityPxMs = (change.position.x - lastX) / dt.toFloat()
                            lastX = change.position.x
                            lastT = change.uptimeMillis
                            targetPos = (startPos + dx / travelPx).coerceIn(0f, 1f)
                            wakeSim()
                        }
                    }
                }
            },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .glassBackdropSource(localBackdrop),
        ) {
            val r = CornerRadius(this.size.height * 0.5f, this.size.height * 0.5f)
            drawRoundRect(trackOff, cornerRadius = r)
            val op = posVal.coerceIn(0f, 1f)
            if (op > 0.005f) {
                val effOn = if (enabled) accent else Color(0xff9ca3af)
                drawRoundRect(effOn.copy(alpha = op), cornerRadius = r)
                if (dark && enabled && accent.luminance() < 0.12f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.18f * op),
                        topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                        size = Size(this.size.width - 1.dp.toPx(), this.size.height - 1.dp.toPx()),
                        cornerRadius = r,
                        style = Stroke(1.dp.toPx()),
                    )
                }
            }
        }

        Box(
            Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height
                    val mX = marginX.toPx()
                    val mT = marginTop.toPx()
                    val mB = marginBot.toPx()
                    val canvasW = ceil(w + mX * 2f).toInt().coerceAtLeast(4)
                    val canvasH = ceil(h + mT + mB).toInt().coerceAtLeast(4)
                    val dPx = density.density
                    val kw = knobW.toPx()
                    val kh = knobH.toPx()
                    val padPx = pad.toPx()
                    val trPx = travel.toPx()
                    val lensScale = 1.55f
                    val unit = (kh * lensScale) / 120f

                    onDrawBehind {
                        val p = pressVal.coerceIn(-0.12f, 1.15f)
                        val pc = p.coerceIn(0f, 1f)
                        val curW = kw * (1f + (lensScale - 1f) * p)
                        val curH = kh * (1f + (lensScale - 1f) * p)
                        val cx = mX + padPx + kw * 0.5f + trPx * posVal.coerceIn(0f, 1f)
                        val cy = mT + h * 0.5f
                        val frost = (1f - pc * 1.28f).coerceIn(0f, 1f)
                        val refract = 6f + (26f - 6f) * pc
                        val bevel = 32f + (58f - 32f) * pc

                        var drew = false
                        if (useAgsl && shader != null && lensLayer != null && localBackdrop != null) {
                            val eff = LiquidGlassExactLensApi33.createEffect(
                                shader = shader,
                                canvasW = canvasW.toFloat(),
                                canvasH = canvasH.toFloat(),
                                centerX = cx,
                                centerY = cy,
                                halfW = curW * 0.5f,
                                halfH = curH * 0.5f,
                                cornerPx = curH * 0.5f,
                                devicePx = dPx,
                                press = pc,
                                clear = true,
                                frostCover = frost,
                                surface = surfaceColor,
                                color = Color.White,
                                frostEdgeColor = Color(0xffe9ebef),
                                dark = dark,
                                disabled = !enabled,
                                refractOverride = refract,
                                bevelOverride = bevel,
                                dispersion = 0.12f,
                                magnification = 0.06f * pc,
                                unitOverride = unit,
                            )
                            if (eff != null) {
                                lensLayer.renderEffect = eff
                                lensLayer.record(IntSize(canvasW, canvasH)) {
                                    drawRect(surfaceColor)
                                    translate(mX, mT) { drawLayer(localBackdrop.layer) }
                                }
                                translate(-mX, -mT) { drawLayer(lensLayer) }
                                drew = true
                            }
                        }
                        if (!drew) {
                            val left = cx - mX - curW * 0.5f
                            val top = h * 0.5f - curH * 0.5f
                            val r = curH * 0.5f
                            val hasLive = if (pc > 0.04f) {
                                drawCompatOpticalRoundRectBackdrop(
                                    backdrop = localBackdrop,
                                    lensLayer = lensLayer,
                                    surfaceColor = surfaceColor,
                                    left = left,
                                    top = top,
                                    width = curW,
                                    height = curH,
                                    cornerRadius = r,
                                    dark = dark,
                                    blurPx = 0f,
                                    centerMag = 1f + 0.08f * pc,
                                    bevelMag = 1.16f + 0.07f * pc,
                                    bevelPx = min(6.dp.toPx(), curH * 0.26f),
                                    press = pc,
                                    isLocalBackdrop = true,
                                    drawShadowFirst = true,
                                    shadowAlphaScale = 0.75f + 0.25f * pc,
                                    shadowElevationScale = 0.75f + 0.20f * pc,
                                )
                            } else false
                            drawCompatLiquidGlassSurface(
                                left = left,
                                top = top,
                                width = curW,
                                height = curH,
                                cornerRadius = r,
                                clear = true,
                                tintColor = Color.White,
                                frostCover = frost,
                                dark = dark,
                                disabled = !enabled,
                                press = pc,
                                hasLiveBackdrop = hasLive,
                                drawShadow = !hasLive,
                                shadowElevationScale = 0.75f,
                            )
                        }
                    }
                },
        )
    }
}

// =================================================================================================
// 5. DateReel — https://liquidglass.onemorethink.dev/docs/date-reel (glass-date-reel.tsx)
// =================================================================================================

internal enum class ExactDateReelMode { DATETIME, DATE, TIME }

/**
 * 1:1 port of GlassDateReel from liquidglass.onemorethink.dev/docs/date-reel:
 * - Proportional user-driven settle & flick:
 *   - Released right on center (`abs(pos - target) < 0.018` and slow): locks immediately with ZERO bounce!
 *   - Released slightly off-center: critically/over-damped `stepExactSpring(omega=17.5, zeta=1.04)` starting
 *     from the user's ACTUAL position and ACTUAL release velocity — moves ONLY the exact remaining fraction!
 *   - Flicked fast: smooth exponential glide `left = (target - pos) * exp(-rate * dt)` landing cleanly on
 *     the velocity-proportional integer entry with ZERO fixed rebound!
 */
@Composable
internal fun ExactLiquidGlassDateReel(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int,
    onChange: (year: Int, month: Int, day: Int, hour: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier,
    mode: ExactDateReelMode = ExactDateReelMode.DATETIME,
    yearRange: IntRange = 2020..2035,
    enabled: Boolean = true,
) {
    val dark = glassIsDark
    val daysInMonth = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val safeDay = day.coerceIn(1, daysInMonth)

    val years = remember(yearRange) { yearRange.toList() }
    val months = remember { (1..12).toList() }
    val days = remember(daysInMonth) { (1..daysInMonth).toList() }
    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..59).toList() }

    val rowH = 36.dp
    val drumHeight = rowH * 7
    val bandColor = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.055f)
    val bandBorder = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)

    Box(
        modifier
            .fillMaxWidth()
            .height(drumHeight),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(rowH)
                .clip(RoundedCornerShape(10.dp))
                .background(bandColor, RoundedCornerShape(10.dp))
                .border(0.75.dp, bandBorder, RoundedCornerShape(10.dp)),
        )

        Row(
            Modifier.fillMaxSize().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            var order = 0
            if (mode == ExactDateReelMode.DATETIME || mode == ExactDateReelMode.DATE) {
                DrumReelColumn(
                    labels = years.map { "$it" },
                    selectedIndex = (year - years.first()).coerceIn(years.indices),
                    cyclic = false,
                    staggerOrder = order++,
                    enabled = enabled,
                    modifier = Modifier.weight(1.25f),
                ) { idx ->
                    onChange(years[idx], month, safeDay, hour, minute)
                }
                DrumReelColumn(
                    labels = months.map { "${it}月" },
                    selectedIndex = (month - 1).coerceIn(months.indices),
                    cyclic = true,
                    staggerOrder = order++,
                    enabled = enabled,
                    modifier = Modifier.weight(1.05f),
                ) { idx ->
                    onChange(year, months[idx], safeDay, hour, minute)
                }
                DrumReelColumn(
                    labels = days.map { "${it}日" },
                    selectedIndex = (safeDay - 1).coerceIn(days.indices),
                    cyclic = true,
                    staggerOrder = order++,
                    enabled = enabled,
                    modifier = Modifier.weight(1.05f),
                ) { idx ->
                    onChange(year, month, days[idx], hour, minute)
                }
            }
            if (mode == ExactDateReelMode.DATETIME || mode == ExactDateReelMode.TIME) {
                DrumReelColumn(
                    labels = hours.map { it.toString().padStart(2, '0') },
                    selectedIndex = hour.coerceIn(hours.indices),
                    cyclic = true,
                    staggerOrder = order++,
                    enabled = enabled,
                    modifier = Modifier.weight(0.95f),
                ) { idx ->
                    onChange(year, month, safeDay, hours[idx], minute)
                }
                Text(
                    ":",
                    color = GlassInk,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 1.dp),
                )
                DrumReelColumn(
                    labels = minutes.map { it.toString().padStart(2, '0') },
                    selectedIndex = minute.coerceIn(minutes.indices),
                    cyclic = true,
                    staggerOrder = order,
                    enabled = enabled,
                    modifier = Modifier.weight(0.95f),
                ) { idx ->
                    onChange(year, month, safeDay, hour, minutes[idx])
                }
            }
        }
    }
}

private fun exactMod(a: Int, n: Int): Int = ((a % n) + n) % n

private fun exactRubberBand(d: Float, limit: Float, resistance: Float): Float {
    val ad = abs(d)
    return sign(d) * ((ad * limit * resistance) / (ad * resistance + limit))
}

@Composable
private fun DrumReelColumn(
    labels: List<String>,
    selectedIndex: Int,
    cyclic: Boolean,
    staggerOrder: Int,
    enabled: Boolean,
    modifier: Modifier,
    onCommit: (Int) -> Unit,
) {
    if (labels.isEmpty()) return
    val count = labels.size
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val vibrate = rememberGlassHaptic()
    val animate = glassAnimationsEnabled()
    val latestCommit by rememberUpdatedState(onCommit)

    val rowPx = with(density) { 36.dp.toPx() }
    val dragPxPerRow = with(density) { 42.dp.toPx() }
    val angleStepRad = (20.0 * PI / 180.0).toFloat()
    val radiusPx = 3.36f * rowPx

    val posState = remember { mutableFloatStateOf(if (animate) selectedIndex - 6f else selectedIndex.toFloat()) }
    var lastCommittedIndex by remember { mutableIntStateOf(selectedIndex) }
    var motionJob by remember { mutableStateOf<Job?>(null) }
    var initialized by remember { mutableStateOf(false) }

    fun land(at: Float): Int {
        val i = at.roundToInt()
        return if (cyclic) i else i.coerceIn(0, count - 1)
    }

    fun finishAt(snapped: Int, notifyUser: Boolean) {
        val finalIdx = if (cyclic) exactMod(snapped, count) else snapped.coerceIn(0, count - 1)
        posState.floatValue = finalIdx.toFloat()
        if (notifyUser && finalIdx != lastCommittedIndex) {
            lastCommittedIndex = finalIdx
            vibrate()
            latestCommit(finalIdx)
        }
    }

    // Overdamped proportional spring settle (zeta = 1.03 => ZERO artificial overshoot; distance = exact remaining error!)
    fun runProportionalSpring(targetInt: Int, initialVelocity: Float, omega: Float = 19f, zeta: Float = 1.03f, notify: Boolean = true) {
        motionJob?.cancel()
        val cur = posState.floatValue
        val remaining = abs(targetInt.toFloat() - cur)
        if (!animate || (remaining < 0.018f && abs(initialVelocity) < 0.35f)) {
            // Already aligned: lock cleanly with ZERO rebound!
            finishAt(targetInt, notify)
            return
        }
        motionJob = scope.launch {
            val sp = ExactSpringState(cur, initialVelocity)
            var lastNanos = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                lastNanos = now
                val moving = stepExactSpring(sp, targetInt.toFloat(), omega, zeta, dt)
                posState.floatValue = sp.x
                if (!moving) break
            }
            finishAt(targetInt, notify)
        }
    }

    // Exponential flick glide (exact glass-date-reel.tsx glide: lands smoothly on integer entry with ZERO rebound!)
    fun runFlickGlide(velocityRowsPerSec: Float) {
        motionJob?.cancel()
        val cur = posState.floatValue
        val outOfBounds = !cyclic && (cur < 0f || cur > count - 1)
        if (outOfBounds || abs(velocityRowsPerSec) < 0.65f || !animate) {
            // Slow release or bounded overdrag: proportional spring ONLY for the actual remaining offset!
            runProportionalSpring(land(cur), velocityRowsPerSec.coerceIn(-4f, 4f))
            return
        }
        val dest = cur + velocityRowsPerSec / 3.0f
        val target = land(dest)
        val dist = target.toFloat() - cur
        // If velocity points away from clamped target or tiny distance, fall back to proportional spring
        if (abs(dist) < 0.15f || sign(dist) != sign(velocityRowsPerSec)) {
            runProportionalSpring(target, velocityRowsPerSec.coerceIn(-4f, 4f))
            return
        }
        val rate = abs(velocityRowsPerSec / dist).coerceIn(2.6f, 9.5f)
        motionJob = scope.launch {
            var lastNanos = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.04f)
                lastNanos = now
                val left = (target.toFloat() - posState.floatValue) * exp(-rate * dt)
                posState.floatValue = target.toFloat() - left
                if (abs(left) < 0.004f) break
            }
            finishAt(target, notifyUser = true)
        }
    }

    // Staggered entrance roll-in (70ms per reel)
    LaunchedEffect(Unit) {
        if (!initialized) {
            initialized = true
            if (animate) {
                delay(staggerOrder * 70L)
                runProportionalSpring(selectedIndex, 0f, omega = 13.5f, zeta = 1.03f, notify = false)
            } else {
                posState.floatValue = selectedIndex.toFloat()
            }
        }
    }

    // External programmatic change (e.g. Reset button)
    LaunchedEffect(selectedIndex) {
        if (initialized && selectedIndex != lastCommittedIndex) {
            lastCommittedIndex = selectedIndex
            val cur = posState.floatValue
            val curIdx = if (cyclic) exactMod(cur.roundToInt(), count) else cur.roundToInt().coerceIn(0, count - 1)
            val target = if (cyclic) {
                val delta = ((selectedIndex - curIdx + count + count / 2) % count) - count / 2
                cur.roundToInt() + delta
            } else {
                selectedIndex
            }
            runProportionalSpring(target, 0f, omega = 14f, zeta = 1.03f, notify = false)
        }
    }

    val centerColor = GlassInk
    val sideColor = GlassSecondary
    val textSizePx = with(density) { 15.5.sp.toPx() }
    val enabledAlpha = if (enabled) 1f else 0.45f

    // Pure draw-phase 3D cylinder reel: ZERO Compose recompositions, ZERO layout passes, locked 120fps!
    Box(
        modifier
            .fillMaxHeight()
            .pointerInput(count, cyclic, enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    motionJob?.cancel()
                    val startY = down.position.y
                    val startPos = posState.floatValue
                    var moved = false
                    var lastY = startY
                    var lastT = down.uptimeMillis
                    var velRowsPerSec = 0f

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            if (!moved) {
                                val centerY = this.size.height * 0.5f
                                val offsetRows = ((down.position.y - centerY) / (rowPx * 0.90f)).roundToInt().coerceIn(-3, 3)
                                if (offsetRows != 0) {
                                    val base = posState.floatValue.roundToInt()
                                    val target = if (cyclic) base + offsetRows else (base + offsetRows).coerceIn(0, count - 1)
                                    runProportionalSpring(target, 0f)
                                }
                            } else {
                                // Clear stale velocity if the finger paused before lifting!
                                val idleMs = (change?.uptimeMillis ?: lastT) - lastT
                                val releaseVel = if (idleMs > 70L) 0f else velRowsPerSec
                                runFlickGlide(releaseVel)
                            }
                            break
                        }
                        val dy = change.position.y - startY
                        if (!moved && abs(dy) > 3.dp.toPx()) moved = true
                        if (moved) {
                            change.consume()
                            val dtSec = ((change.uptimeMillis - lastT) / 1000f).coerceAtLeast(0.004f)
                            val stepRows = -(change.position.y - lastY) / dragPxPerRow
                            velRowsPerSec = velRowsPerSec * 0.35f + (stepRows / dtSec) * 0.65f
                            lastY = change.position.y
                            lastT = change.uptimeMillis
                            val rawPos = startPos - dy / dragPxPerRow
                            posState.floatValue = if (cyclic) {
                                rawPos
                            } else {
                                when {
                                    rawPos < 0f -> -exactRubberBand(-rawPos, 3f, 0.5f)
                                    rawPos > count - 1 -> (count - 1) + exactRubberBand(rawPos - (count - 1), 3f, 0.5f)
                                    else -> rawPos
                                }
                            }
                        }
                    }
                }
            }
            .drawWithCache {
                val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    textSize = textSizePx
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    color = centerColor.toArgb()
                }
                val sidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    textSize = textSizePx
                    typeface = Typeface.DEFAULT
                    color = sideColor.toArgb()
                }
                val centerBaseline = -(centerPaint.descent() + centerPaint.ascent()) * 0.5f
                val sideBaseline = -(sidePaint.descent() + sidePaint.ascent()) * 0.5f
                val centerRgb = centerColor.toArgb() and 0x00FFFFFF
                val sideRgb = sideColor.toArgb() and 0x00FFFFFF

                onDrawBehind {
                    val pos = posState.floatValue
                    val baseIdx = pos.roundToInt()
                    val cx = this.size.width * 0.5f
                    val cy = this.size.height * 0.5f
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        for (offset in -4..4) {
                            val rowIndex = baseIdx + offset
                            if (!cyclic && rowIndex !in 0 until count) continue
                            val entryIdx = if (cyclic) exactMod(rowIndex, count) else rowIndex
                            val delta = rowIndex - pos
                            val theta = delta * angleStepRad
                            if (abs(theta) >= (PI * 0.48).toFloat()) continue

                            val cosT = cos(theta).coerceAtLeast(0f)
                            val sinT = sin(theta)
                            val persp = 4f / (4f + (1f - cosT))
                            val a = (cosT.pow(1.5f).coerceIn(0f, 1f) * enabledAlpha * 255f).roundToInt().coerceIn(0, 255)
                            if (a <= 2) continue

                            val isCenter = abs(delta) < 0.5f
                            val p = if (isCenter) centerPaint else sidePaint
                            p.color = (a shl 24) or (if (isCenter) centerRgb else sideRgb)
                            val baseline = if (isCenter) centerBaseline else sideBaseline

                            native.save()
                            native.translate(cx, cy + sinT * radiusPx * persp)
                            native.scale(persp, (cosT * persp).coerceAtLeast(0.08f))
                            native.drawText(labels[entryIdx], 0f, baseline, p)
                            native.restore()
                        }
                    }
                }
            },
    )
}
