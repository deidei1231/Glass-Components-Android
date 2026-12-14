package com.glasscomponents.android.glass

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Tiered optical rendering capability across Android 8.0 (API 26) through Android 17 (API 37+):
 * - [AGSL_REFRACTION]: API 33+ — Full AGSL RuntimeShader refraction, dispersion, SDF bevel, and blur chain.
 * - [GPU_BLUR_LENS]: API 31–32 — Live backdrop capture + hardware RenderEffect Gaussian blur +
 *   2-zone optical bevel lens refraction + vibrancy boost + chromatic prism rim.
 * - [OPTICAL_CANVAS]: API 26–30 — Live hardware GraphicsLayer backdrop capture + 2-zone optical bevel
 *   lens refraction + multi-tap optical frost softening + vibrancy boost + 3D bevel, chromatic Fresnel rim,
 *   gooey Bezier droplet bridge, and smooth outside-only drop shadows (BlurMaskFilter on API 28–30,
 *   Gaussian rings on API 26–27).
 */
internal enum class GlassRenderTier {
    AGSL_REFRACTION,
    GPU_BLUR_LENS,
    OPTICAL_CANVAS,
}

internal fun resolveGlassRenderTier(sdkInt: Int = Build.VERSION.SDK_INT): GlassRenderTier = when {
    sdkInt >= Build.VERSION_CODES.TIRAMISU -> GlassRenderTier.AGSL_REFRACTION
    sdkInt >= Build.VERSION_CODES.S -> GlassRenderTier.GPU_BLUR_LENS
    else -> GlassRenderTier.OPTICAL_CANVAS
}

/**
 * API 31–32 hardware Gaussian blur helper (RenderEffect.createBlurEffect).
 */
@Keep
@RequiresApi(Build.VERSION_CODES.S)
internal object LiquidGlassBlurApi31 {
    fun createBlurEffect(radiusPx: Float): androidx.compose.ui.graphics.RenderEffect? {
        if (radiusPx <= 0.6f) return null
        return runCatching {
            RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP).asComposeRenderEffect()
        }.getOrNull()
    }
}

/**
 * UI-thread Paint & BlurMaskFilter cache to avoid per-frame allocations during 60–120fps animations
 * on Android 8.0–12L devices.
 */
private object CompatShadowCache {
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val filters = object : LinkedHashMap<Int, BlurMaskFilter>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, BlurMaskFilter>?): Boolean = size > 24
    }

    fun ringPaint(argb: Int): Paint = ringPaint.apply { color = argb }

    fun blurPaint(argb: Int, radiusPx: Float): Paint {
        val bucket = radiusPx.roundToInt().coerceIn(2, 128)
        val filter = filters.getOrPut(bucket) {
            BlurMaskFilter(bucket.toFloat(), BlurMaskFilter.Blur.NORMAL)
        }
        return blurPaint.apply {
            color = argb
            maskFilter = filter
        }
    }
}

/**
 * Cached vibrancy saturation filters and reusable Compose layer paint for zero-allocation optical rendering
 * on Android 8.0–12L.
 */
private object CompatOpticalCache {
    val lensVibrancyFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix().apply { setToSaturation(1.26f) },
    )
    val cardVibrancyFilter: ColorFilter = ColorFilter.colorMatrix(
        ColorMatrix().apply { setToSaturation(1.42f) },
    )
    val frostTapPaint: androidx.compose.ui.graphics.Paint = androidx.compose.ui.graphics.Paint().apply {
        alpha = 0.28f
    }
    val frostTapPaintStrong: androidx.compose.ui.graphics.Paint = androidx.compose.ui.graphics.Paint().apply {
        alpha = 0.34f
    }
}

/**
 * Draws the live hardware-accelerated optical backdrop inside a rounded rectangle on Android 8.0–12L (API 26–32):
 * - **Center lens zone**: real-time magnification (`centerMag`) + optical vibrancy boost (`ColorMatrix` saturation).
 * - **Frosted blur**: native GPU `RenderEffect.createBlurEffect` on API 31–32; smooth 4-tap radial optical bokeh
 *   softening pass on API 26–30 when `blurPx > 1.2f` (zero CPU bitmap readback).
 * - **Outer optical bevel refraction ring**: clips to the glass bevel perimeter (`bevelPx` thick) and re-samples
 *   the live backdrop at a higher inward magnification (`bevelMag`), visibly curving background shapes & colors
 *   around all 4 edges and rounded corners just like thick curved glass.
 * - **Chromatic prism glint**: subtle cool-cyan / warm-amber spectral fringe along the optical bevel transition.
 *
 * Returns `true` if a live backdrop was successfully rendered.
 */
internal fun DrawScope.drawCompatOpticalRoundRectBackdrop(
    backdrop: GlassBackdrop?,
    lensLayer: GraphicsLayer?,
    surfaceColor: Color,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    cornerRadius: Float,
    dark: Boolean,
    blurPx: Float,
    centerMag: Float,
    bevelMag: Float,
    bevelPx: Float,
    press: Float = 0f,
    isCard: Boolean = false,
    targetCoords: LayoutCoordinates? = null,
    isLocalBackdrop: Boolean = false,
    drawShadowFirst: Boolean = false,
    shadowAlphaScale: Float = 1f,
    shadowElevationScale: Float = 1f,
): Boolean {
    if (backdrop == null || lensLayer == null || width <= 2f || height <= 2f) return false

    // Resolve backdrop -> local coordinate transform
    var originX = 0f
    var originY = 0f
    var sx = 1f
    var sy = 1f
    if (!isLocalBackdrop) {
        val src = backdrop.coordinates.value ?: return false
        val dst = targetCoords ?: return false
        if (!src.isAttached || !dst.isAttached || src.findRootCoordinates() !== dst.findRootCoordinates()) {
            return false
        }
        val start = src.localPositionOf(dst, Offset(left, top))
        val end = src.localPositionOf(dst, Offset(left + width, top + height))
        sx = (end.x - start.x) / width
        sy = (end.y - start.y) / height
        if (!sx.isFinite() || !sy.isFinite() || sx <= 0f || sy <= 0f) return false
        originX = start.x
        originY = start.y
    } else {
        originX = left
        originY = top
    }

    val r = cornerRadius.coerceAtMost(min(width, height) * 0.5f)
    val outerPath = Path().apply {
        addRoundRect(RoundRect(left, top, left + width, top + height, CornerRadius(r, r)))
    }
    val effBevel = bevelPx.coerceAtLeast(2f).coerceAtMost(min(width, height) * 0.36f)
    val hasBevelRing = width > effBevel * 2.4f && height > effBevel * 2.4f
    val bevelRingPath = if (hasBevelRing) {
        val innerR = (r - effBevel * 0.72f).coerceAtLeast(1f)
        val innerPath = Path().apply {
            addRoundRect(
                RoundRect(
                    left + effBevel,
                    top + effBevel,
                    left + width - effBevel,
                    top + height - effBevel,
                    CornerRadius(innerR, innerR),
                ),
            )
        }
        Path().apply { op(outerPath, innerPath, PathOperation.Difference) }
    } else null

    val recW = ceil(width).toInt().coerceAtLeast(2)
    val recH = ceil(height).toInt().coerceAtLeast(2)
    val centerLocal = Offset(width * 0.5f, height * 0.5f)
    val supportsGpuBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    lensLayer.colorFilter = if (isCard) CompatOpticalCache.cardVibrancyFilter else CompatOpticalCache.lensVibrancyFilter
    lensLayer.renderEffect = if (supportsGpuBlur && blurPx > 0.6f) {
        LiquidGlassBlurApi31.createBlurEffect(blurPx)
    } else {
        null
    }

    fun DrawScope.replayBackdrop(mag: Float, dx: Float = 0f, dy: Float = 0f) {
        translate(dx, dy) {
            scale(mag, mag, centerLocal) {
                scale(1f / sx, 1f / sy, Offset.Zero) {
                    translate(-originX, -originY) {
                        drawLayer(backdrop.layer)
                    }
                }
            }
        }
    }

    // 1. Record magnified center lens (+ multi-tap optical frost softening on API 26–30 when blurPx > 1.2f)
    // Resolve density outside record(). The nested CanvasDrawScope can point back to itself on API 29.
    val maxTap = 10.dp.toPx()
    lensLayer.record(IntSize(recW, recH)) {
        drawRect(surfaceColor)
        replayBackdrop(centerMag)

        if (!supportsGpuBlur && blurPx > 1.2f) {
            // Smooth 4-tap radial optical bokeh frost on Android 8–11 (zero Bitmap readback)
            val tapDist = (blurPx * 0.62f).coerceIn(1.2f, maxTap)
            val boundsRect = Rect(0f, 0f, width, height)
            val tapPaint = if (blurPx > 6f) CompatOpticalCache.frostTapPaintStrong else CompatOpticalCache.frostTapPaint
            val offsets = arrayOf(
                Offset(-tapDist, -tapDist * 0.72f),
                Offset(tapDist, -tapDist * 0.72f),
                Offset(-tapDist * 0.72f, tapDist),
                Offset(tapDist * 0.72f, tapDist),
            )
            for (o in offsets) {
                drawContext.canvas.saveLayer(boundsRect, tapPaint)
                replayBackdrop(centerMag, o.x, o.y)
                drawContext.canvas.restore()
            }
        }
    }

    // Optional outside-only drop shadow before clipped glass interior
    if (drawShadowFirst) {
        drawCompatOutsideRoundRectShadow(
            left = left,
            top = top,
            width = width,
            height = height,
            cornerRadius = r,
            dark = dark,
            alphaScale = shadowAlphaScale,
            elevationScale = shadowElevationScale,
        )
    }

    // 2. Draw magnified + vibrancy-boosted center lens
    clipPath(outerPath) {
        translate(left, top) { drawLayer(lensLayer) }
    }

    // 3. Draw outer thick-glass bevel refraction ring (stronger inward bend along all 4 edges & corners!)
    if (bevelRingPath != null && bevelMag > centerMag + 0.01f) {
        val ringCenter = Offset(left + width * 0.5f, top + height * 0.5f)
        clipPath(bevelRingPath) {
            translate(left, top) {
                scale(bevelMag, bevelMag, centerLocal) {
                    scale(1f / sx, 1f / sy, Offset.Zero) {
                        translate(-originX, -originY) {
                            drawLayer(backdrop.layer)
                        }
                    }
                }
            }
            // Chromatic prism dispersion accents along the curved optical bevel (cool cyan left/top, warm amber bottom/right)
            val dispBoost = (1f + press * 0.35f) * (if (isCard) 0.90f else 1.0f)
            drawRect(
                brush = Brush.linearGradient(
                    0f to Color(0xff58d2ff).copy(alpha = ((if (dark) 0.14f else 0.18f) * dispBoost).coerceIn(0f, 0.30f)),
                    0.34f to Color.Transparent,
                    0.66f to Color.Transparent,
                    1f to Color(0xffffb56b).copy(alpha = ((if (dark) 0.13f else 0.16f) * dispBoost).coerceIn(0f, 0.28f)),
                    start = Offset(left, top),
                    end = Offset(left + width, top + height),
                ),
                topLeft = Offset(left, top),
                size = Size(width, height),
            )
            // Subtle bevel-edge internal glass thickness highlight
            drawRect(
                brush = Brush.radialGradient(
                    0f to Color.Transparent,
                    0.72f to Color.Transparent,
                    1f to Color.White.copy(alpha = if (dark) 0.08f else 0.14f),
                    center = ringCenter,
                    radius = max(width, height) * 0.58f,
                ),
                topLeft = Offset(left, top),
                size = Size(width, height),
            )
        }
    }

    return true
}

/**
 * Draws the live hardware-accelerated optical backdrop inside an arbitrary [Path] on Android 8.0–12L (API 26–32),
 * used for the gooey Liquid Glass Input capsule + droplet silhouette.
 */
internal fun DrawScope.drawCompatOpticalPathBackdrop(
    backdrop: GlassBackdrop?,
    lensLayer: GraphicsLayer?,
    targetCoords: LayoutCoordinates?,
    surfaceColor: Color,
    path: Path,
    width: Float,
    height: Float,
    blurPx: Float,
    centerMag: Float = 1.035f,
): Boolean {
    if (backdrop == null || lensLayer == null || width <= 2f || height <= 2f) return false
    val src = backdrop.coordinates.value ?: return false
    val dst = targetCoords ?: return false
    if (!src.isAttached || !dst.isAttached || src.findRootCoordinates() !== dst.findRootCoordinates()) {
        return false
    }
    val start = src.localPositionOf(dst, Offset.Zero)
    val end = src.localPositionOf(dst, Offset(width, height))
    val sx = (end.x - start.x) / width
    val sy = (end.y - start.y) / height
    if (!sx.isFinite() || !sy.isFinite() || sx <= 0f || sy <= 0f) return false

    val recW = ceil(width).toInt().coerceAtLeast(2)
    val recH = ceil(height).toInt().coerceAtLeast(2)
    val centerLocal = Offset(width * 0.5f, height * 0.5f)
    val supportsGpuBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    lensLayer.colorFilter = CompatOpticalCache.lensVibrancyFilter
    lensLayer.renderEffect = if (supportsGpuBlur && blurPx > 0.6f) {
        LiquidGlassBlurApi31.createBlurEffect(blurPx)
    } else {
        null
    }

    fun DrawScope.replay(dx: Float = 0f, dy: Float = 0f) {
        translate(dx, dy) {
            scale(centerMag, centerMag, centerLocal) {
                scale(1f / sx, 1f / sy, Offset.Zero) {
                    translate(-start.x, -start.y) {
                        drawLayer(backdrop.layer)
                    }
                }
            }
        }
    }

    val maxTap = 8.dp.toPx()
    lensLayer.record(IntSize(recW, recH)) {
        drawRect(surfaceColor)
        replay()
        if (!supportsGpuBlur && blurPx > 1.2f) {
            val tapDist = (blurPx * 0.55f).coerceIn(1.2f, maxTap)
            val boundsRect = Rect(0f, 0f, width, height)
            val offsets = arrayOf(
                Offset(-tapDist, -tapDist * 0.7f),
                Offset(tapDist, -tapDist * 0.7f),
                Offset(-tapDist * 0.7f, tapDist),
                Offset(tapDist * 0.7f, tapDist),
            )
            for (o in offsets) {
                drawContext.canvas.saveLayer(boundsRect, CompatOpticalCache.frostTapPaint)
                replay(o.x, o.y)
                drawContext.canvas.restore()
            }
        }
    }

    clipPath(path) { drawLayer(lensLayer) }
    return true
}

/**
 * Cross-version blur-reveal modifier:
 * - On API 31+: applies native [Modifier.blur] when [blurDp] > 0.25dp.
 * - On API 26–30: smoothly compensates with subtle optical scale + soft vertical float + alpha,
 *   preserving the organic liquid materialization feel without abrupt pops.
 */
internal fun Modifier.compatBlurReveal(
    blurDp: Dp,
    revealProgress: Float,
    minScale: Float = 0.92f,
    shiftYPx: Float = 0f,
    alphaOverride: Float? = null,
): Modifier {
    val p = revealProgress.coerceIn(0f, 1f)
    val effAlpha = (alphaOverride ?: p).coerceIn(0f, 1f)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp.value > 0.25f) {
        this.blur(blurDp).graphicsLayer { alpha = effAlpha }
    } else {
        val inv = 1f - p
        val s = minScale + (1f - minScale) * p
        this.graphicsLayer {
            scaleX = s
            scaleY = s
            translationY = shiftYPx * inv
            alpha = effAlpha
        }
    }
}

/**
 * Pure math & Path builder for the Liquid Glass Input gooey clear-button droplet on API 26–32.
 * Constructs a single continuous concave-neck Path between the retracting capsule body and the
 * trailing circular droplet whenever [bridgePx] > 1.2px, then cleanly pinches off into two shapes.
 */
internal object LiquidGlassGooeyPathCompat {
    internal data class BridgeGeometry(
        val connected: Boolean,
        val bodyWidth: Float,
        val dropCenterX: Float,
        val waistHalfHeight: Float,
    )

    fun computeGeometry(
        hostW: Float,
        hostH: Float,
        pullPx: Float,
        bridgePx: Float,
        dropletVisible: Boolean,
    ): BridgeGeometry {
        val r = (hostH * 0.5f).coerceAtLeast(1f)
        val bodyW = (hostW - pullPx).coerceIn(hostH, hostW)
        val dropCx = hostW - r
        if (!dropletVisible || pullPx <= 0.5f) {
            return BridgeGeometry(connected = false, bodyWidth = bodyW, dropCenterX = dropCx, waistHalfHeight = 0f)
        }
        val bodyRightCx = bodyW - r
        val centerDist = (dropCx - bodyRightCx).coerceAtLeast(0f)
        if (bridgePx <= 1.2f || centerDist >= hostH * 1.18f) {
            return BridgeGeometry(connected = false, bodyWidth = bodyW, dropCenterX = dropCx, waistHalfHeight = 0f)
        }
        val gap = (centerDist - hostH).coerceAtLeast(0f)
        val bridgeFactor = (bridgePx / (hostH * 0.34f)).coerceIn(0f, 1f)
        val waistHalfH = (r * (0.16f + 0.68f * bridgeFactor) * (1f - (gap / (hostH * 0.55f)).coerceIn(0f, 0.85f)))
            .coerceIn(1.5f, r * 0.92f)
        return BridgeGeometry(connected = true, bodyWidth = bodyW, dropCenterX = dropCx, waistHalfHeight = waistHalfH)
    }

    fun buildPath(
        hostW: Float,
        hostH: Float,
        pullPx: Float,
        bridgePx: Float,
        dropletVisible: Boolean,
    ): Path {
        val path = Path()
        val r = (hostH * 0.5f).coerceAtLeast(1f)
        val geom = computeGeometry(hostW, hostH, pullPx, bridgePx, dropletVisible)
        val bodyRect = RoundRect(0f, 0f, geom.bodyWidth, hostH, CornerRadius(r, r))

        if (!dropletVisible || pullPx <= 0.5f) {
            path.addRoundRect(bodyRect)
            return path
        }

        val dropCx = geom.dropCenterX
        val dropCy = r
        path.addRoundRect(bodyRect)
        path.addOval(Rect(dropCx - r, dropCy - r, dropCx + r, dropCy + r))

        if (!geom.connected) {
            return path
        }

        val bodyRightCx = geom.bodyWidth - r
        val joinXLeft = (bodyRightCx + r * 0.25f).coerceAtMost((bodyRightCx + dropCx) * 0.5f)
        val joinXRight = (dropCx - r * 0.25f).coerceAtLeast((bodyRightCx + dropCx) * 0.5f)
        val midX = (joinXLeft + joinXRight) * 0.5f

        val dxL = (joinXLeft - bodyRightCx).coerceIn(0f, r * 0.92f)
        val yL = sqrt(max(r * r - dxL * dxL, 1f))
        val dxR = (dropCx - joinXRight).coerceIn(0f, r * 0.92f)
        val yR = sqrt(max(r * r - dxR * dxR, 1f))

        val bridge = Path().apply {
            moveTo(joinXLeft, r - yL)
            cubicTo(
                midX, r - geom.waistHalfHeight,
                midX, r - geom.waistHalfHeight,
                joinXRight, r - yR,
            )
            lineTo(joinXRight, r + yR)
            cubicTo(
                midX, r + geom.waistHalfHeight,
                midX, r + geom.waistHalfHeight,
                joinXLeft, r + yL,
            )
            close()
        }
        path.op(path, bridge, PathOperation.Union)
        return path
    }
}

/**
 * Draws a clean, outside-only two-layer soft drop shadow that works smoothly down to Android 8.0 (API 26):
 * - API 28+ (Android 9+): hardware-accelerated two-layer [BlurMaskFilter] (near + far).
 * - API 26–27 (Android 8.0–8.1): smooth 6-ring Gaussian-falloff soft shadow (zero harsh black blocks).
 */
internal fun DrawScope.drawCompatOutsideRoundRectShadow(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    cornerRadius: Float,
    dark: Boolean,
    alphaScale: Float = 1f,
    elevationScale: Float = 1f,
    tintColor: Color? = null,
) {
    if (width <= 2f || height <= 2f || alphaScale <= 0.01f) return
    val r = cornerRadius.coerceAtMost(min(width, height) * 0.5f)
    val clipMask = Path().apply {
        addRoundRect(RoundRect(left, top, left + width, top + height, CornerRadius(r, r)))
    }
    val baseColor = tintColor ?: Color.Black
    val nearAlpha = ((if (dark) 0.30f else 0.11f) * alphaScale).coerceIn(0f, 0.55f)
    val farAlpha = ((if (dark) 0.22f else 0.075f) * alphaScale).coerceIn(0f, 0.42f)
    val nearDy = (3.5.dp.toPx() * elevationScale)
    val farDy = (9.dp.toPx() * elevationScale)

    clipPath(clipMask, ClipOp.Difference) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val farBlur = (18.dp.toPx() * elevationScale).coerceAtLeast(2f)
            val nearBlur = (6.dp.toPx() * elevationScale).coerceAtLeast(1.5f)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRoundRect(
                    left + 1.5f,
                    top + farDy,
                    left + width - 1.5f,
                    top + height + farDy,
                    r,
                    r,
                    CompatShadowCache.blurPaint(baseColor.copy(alpha = farAlpha).toArgb(), farBlur),
                )
                canvas.nativeCanvas.drawRoundRect(
                    left + 0.5f,
                    top + nearDy,
                    left + width - 0.5f,
                    top + height + nearDy,
                    r,
                    r,
                    CompatShadowCache.blurPaint(baseColor.copy(alpha = nearAlpha).toArgb(), nearBlur),
                )
            }
        } else {
            // Android 8.0–8.1 (API 26–27): 6-ring Gaussian-approximated soft drop shadow
            val maxSpread = (11.dp.toPx() * elevationScale).coerceAtLeast(3f)
            val totalAlpha = (nearAlpha + farAlpha) * 0.42f
            drawIntoCanvas { canvas ->
                val steps = 6
                for (i in steps downTo 1) {
                    val t = i.toFloat() / steps.toFloat()
                    val weight = exp((-t * t * 2.2f).toDouble()).toFloat()
                    val ringAlpha = (totalAlpha * weight * 0.44f).coerceIn(0f, 0.35f)
                    val spreadX = maxSpread * t * 0.42f
                    val spreadTop = maxSpread * t * 0.12f
                    val spreadBot = maxSpread * t * 0.85f
                    val dy = nearDy * 0.5f + farDy * 0.65f * t
                    val paint = CompatShadowCache.ringPaint(baseColor.copy(alpha = ringAlpha).toArgb())
                    val ringR = (r + spreadX * 0.45f).coerceAtMost((height + spreadBot) * 0.5f)
                    canvas.nativeCanvas.drawRoundRect(
                        left - spreadX,
                        top + dy - spreadTop,
                        left + width + spreadX,
                        top + height + dy + spreadBot,
                        ringR,
                        ringR,
                        paint,
                    )
                }
            }
        }
    }
}

/**
 * Draws a soft outside-only drop shadow for an arbitrary [Path] (used for the gooey Input + Droplet silhouette).
 */
internal fun DrawScope.drawCompatOutsidePathShadow(
    path: Path,
    boundsWidth: Float,
    boundsHeight: Float,
    dark: Boolean,
    alphaScale: Float = 1f,
) {
    if (boundsWidth <= 2f || boundsHeight <= 2f || alphaScale <= 0.01f) return
    val nearAlpha = ((if (dark) 0.28f else 0.10f) * alphaScale).coerceIn(0f, 0.50f)
    val farAlpha = ((if (dark) 0.20f else 0.07f) * alphaScale).coerceIn(0f, 0.38f)
    val nearDy = 3.dp.toPx()
    val farDy = 8.dp.toPx()

    clipPath(path, ClipOp.Difference) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val androidPath = path.asAndroidPath()
            val farBlur = 16.dp.toPx()
            val nearBlur = 5.dp.toPx()
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.save()
                canvas.nativeCanvas.translate(0f, farDy)
                canvas.nativeCanvas.drawPath(
                    androidPath,
                    CompatShadowCache.blurPaint(Color.Black.copy(alpha = farAlpha).toArgb(), farBlur),
                )
                canvas.nativeCanvas.restore()

                canvas.nativeCanvas.save()
                canvas.nativeCanvas.translate(0f, nearDy)
                canvas.nativeCanvas.drawPath(
                    androidPath,
                    CompatShadowCache.blurPaint(Color.Black.copy(alpha = nearAlpha).toArgb(), nearBlur),
                )
                canvas.nativeCanvas.restore()
            }
        } else {
            val steps = 5
            val baseA = (nearAlpha + farAlpha) * 0.34f
            for (i in steps downTo 1) {
                val t = i.toFloat() / steps.toFloat()
                val ringA = (baseA * exp((-t * t * 2.0f).toDouble()).toFloat()).coerceIn(0f, 0.25f)
                val dy = nearDy * 0.4f + farDy * 0.75f * t
                val sX = 1f + 0.012f * t
                val sY = 1f + 0.045f * t
                translate(0f, dy) {
                    scale(sX, sY, Offset(boundsWidth * 0.5f, boundsHeight * 0.5f)) {
                        drawPath(path, Color.Black.copy(alpha = ringA))
                    }
                }
            }
        }
    }
}

/**
 * High-craft optical Liquid Glass surface renderer for Android 8.0–12L (API 26–32).
 * Faithfully reproduces the visual layers of the API 33+ AGSL shader:
 * 1. Two-layer outside-only soft drop shadow (with tinted caustic shadow on Tinted glass)
 * 2. Crystal-translucent depth-graded tint veil (calibrated to let the live 2-zone refracted backdrop shine through!)
 * 3. Overhead crystalline dome reflection
 * 4. Multi-band 3D inner bevel depth shading along top/left edges
 * 5. Warm internal bottom caustic bounce (`#fff2e4`)
 * 6. Radiant press GLOW + anchored fingertip white LIGHT
 * 7. Studio Fresnel rim with diagonal iOS 26 shine & cool-cyan / warm-amber chromatic prism accents
 * 8. Delicate outer hairline & crisp iOS 26 disabled glass bevel
 */
internal fun DrawScope.drawCompatLiquidGlassSurface(
    left: Float = 0f,
    top: Float = 0f,
    width: Float = size.width,
    height: Float = size.height,
    cornerRadius: Float,
    clear: Boolean,
    tintColor: Color,
    frostCover: Float,
    dark: Boolean,
    disabled: Boolean = false,
    press: Float = 0f,
    glowStrength: Float = 0f,
    glowSpread: Float = 0f,
    lightStrength: Float = 0f,
    anchor: Offset = Offset(left + width * 0.5f, top + height * 0.5f),
    hasLiveBackdrop: Boolean = false,
    isCard: Boolean = false,
    drawShadow: Boolean = true,
    shadowElevationScale: Float = 1f,
) {
    if (width <= 2f || height <= 2f) return
    val r = cornerRadius.coerceAtMost(min(width, height) * 0.5f)
    val cr = CornerRadius(r, r)
    val topLeft = Offset(left, top)
    val boxSize = Size(width, height)
    val pc = press.coerceIn(0f, 1.15f)
    val frost = frostCover.coerceIn(0f, 1f)

    // 1. Outside-only soft drop shadow
    if (drawShadow) {
        val shadowTint = if (!clear && !disabled && tintColor.luminance() > 0.08f && tintColor.luminance() < 0.85f) {
            tintColor
        } else null
        val shAlpha = when {
            disabled -> 0.72f + 0.28f * pc
            else -> 0.85f + 0.30f * pc
        }
        drawCompatOutsideRoundRectShadow(
            left = left,
            top = top,
            width = width,
            height = height,
            cornerRadius = r,
            dark = dark,
            alphaScale = shAlpha,
            elevationScale = shadowElevationScale * (1f + pc * 0.16f),
            tintColor = shadowTint,
        )
    }

    // 2. Optical glass body fill (calibrated for live magnified+refracted backdrop across API 26–32)
    val bodyBrush = when {
        disabled -> {
            val base = if (dark) Color(0xff3a3b40) else Color(0xffd2d3d7)
            val hi = if (dark) Color(0xff474950) else Color(0xffdfe0e5)
            val lo = if (dark) Color(0xff2d2f34) else Color(0xffc5c7cd)
            val a = if (hasLiveBackdrop && clear) 0.72f else 0.94f
            Brush.verticalGradient(
                0f to hi.copy(alpha = a),
                0.55f to base.copy(alpha = a),
                1f to lo.copy(alpha = a),
                startY = top,
                endY = top + height,
            )
        }
        !clear -> {
            val hi = Color(
                red = min(1f, tintColor.red * 1.10f + 0.05f),
                green = min(1f, tintColor.green * 1.10f + 0.05f),
                blue = min(1f, tintColor.blue * 1.12f + 0.05f),
                alpha = 0.95f,
            )
            val lo = Color(
                red = (tintColor.red * 0.86f).coerceIn(0f, 1f),
                green = (tintColor.green * 0.86f).coerceIn(0f, 1f),
                blue = (tintColor.blue * 0.90f).coerceIn(0f, 1f),
                alpha = 0.98f,
            )
            Brush.verticalGradient(
                0f to hi,
                0.48f to tintColor.copy(alpha = 0.96f),
                1f to lo,
                startY = top,
                endY = top + height,
            )
        }
        hasLiveBackdrop -> {
            // Live magnified + bevel-refracted backdrop is underneath: keep crystal clear so background pops!
            val veilAlpha = if (isCard) {
                (0.08f + frost * 0.56f).coerceIn(0.06f, 0.80f)
            } else {
                (0.05f + frost * 0.72f + pc * 0.03f).coerceIn(0.04f, 0.86f)
            }
            val topCol = if (dark) Color(0xff1e212a).copy(alpha = veilAlpha * 0.88f) else Color.White.copy(alpha = veilAlpha)
            val botCol = if (dark) Color(0xff12151d).copy(alpha = (veilAlpha * 1.06f).coerceAtMost(0.90f)) else Color(0xfff1f5fb).copy(alpha = veilAlpha * 0.90f)
            Brush.verticalGradient(0f to topCol, 1f to botCol, startY = top, endY = top + height)
        }
        else -> {
            // No-backdrop fallback (when component is placed outside GlassBackdropBox)
            val baseA = if (isCard) {
                if (dark) (0.38f + frost * 0.48f).coerceIn(0.32f, 0.90f)
                else (0.36f + frost * 0.50f).coerceIn(0.30f, 0.92f)
            } else {
                if (dark) (0.20f + frost * 0.64f + pc * 0.06f).coerceIn(0.16f, 0.92f)
                else (0.30f + frost * 0.58f + pc * 0.06f).coerceIn(0.24f, 0.94f)
            }
            val topCol = if (dark) Color(0xff2a2e39).copy(alpha = (baseA * 0.95f).coerceIn(0f, 1f)) else Color.White.copy(alpha = (baseA * 1.05f).coerceIn(0f, 0.96f))
            val midCol = if (dark) Color(0xff1a1d26).copy(alpha = baseA) else Color(0xfff7f9fc).copy(alpha = (baseA * 0.92f).coerceIn(0f, 0.94f))
            val botCol = if (dark) Color(0xff141720).copy(alpha = (baseA * 1.08f).coerceIn(0f, 0.95f)) else Color(0xffeaf0f8).copy(alpha = (baseA * 0.96f).coerceIn(0f, 0.94f))
            Brush.verticalGradient(
                0f to topCol,
                0.52f to midCol,
                1f to botCol,
                startY = top,
                endY = top + height,
            )
        }
    }
    drawRoundRect(bodyBrush, topLeft, boxSize, cr)

    // 3. Overhead crystalline dome specular reflection
    val domeAlpha = when {
        isCard -> if (dark) 0.07f else 0.12f
        !clear -> if (dark) 0.16f else 0.22f
        else -> if (dark) 0.13f else 0.26f
    }
    drawRoundRect(
        brush = Brush.radialGradient(
            0f to Color.White.copy(alpha = domeAlpha),
            0.55f to Color.White.copy(alpha = domeAlpha * 0.26f),
            1f to Color.Transparent,
            center = Offset(left + width * 0.30f, top + height * 0.08f),
            radius = max(width * 0.62f, height * 0.95f),
        ),
        topLeft = topLeft,
        size = boxSize,
        cornerRadius = cr,
    )

    // 4. Multi-band 3D inner bevel depth along top/left edges (matches AGSL innerBand + deepBand)
    val bevelInset = min(2.6.dp.toPx(), min(width, height) * 0.13f)
    val innerShadeAlpha = if (dark) 0.24f else 0.085f
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.Black.copy(alpha = innerShadeAlpha),
            0.38f to Color.Transparent,
            1f to Color.Transparent,
            start = Offset(left, top),
            end = Offset(left + width * 0.62f, top + height * 0.72f),
        ),
        topLeft = Offset(left + bevelInset * 0.5f, top + bevelInset * 0.5f),
        size = Size((width - bevelInset).coerceAtLeast(1f), (height - bevelInset).coerceAtLeast(1f)),
        cornerRadius = CornerRadius((r - bevelInset * 0.5f).coerceAtLeast(0f)),
        style = Stroke(bevelInset),
    )
    // Secondary softer deep bevel ring for authentic curved-glass thickness
    val deepInset = min(6.dp.toPx(), min(width, height) * 0.22f)
    if (width > deepInset * 2.5f && height > deepInset * 2.5f) {
        drawRoundRect(
            brush = Brush.linearGradient(
                0f to Color.Black.copy(alpha = if (dark) 0.11f else 0.04f),
                0.45f to Color.Transparent,
                1f to Color.White.copy(alpha = if (dark) 0.05f else 0.09f),
                start = Offset(left, top),
                end = Offset(left + width, top + height),
            ),
            topLeft = Offset(left + deepInset * 0.5f, top + deepInset * 0.5f),
            size = Size((width - deepInset).coerceAtLeast(1f), (height - deepInset).coerceAtLeast(1f)),
            cornerRadius = CornerRadius((r - deepInset * 0.5f).coerceAtLeast(0f)),
            style = Stroke(deepInset * 0.55f),
        )
    }

    // 5. Warm internal bottom caustic bounce
    val causticAlpha = (if (isCard) 0.08f else 0.13f) + pc * 0.06f
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to Color.Transparent,
            0.66f to Color.Transparent,
            1f to Color(0xfffff2e4).copy(alpha = causticAlpha.coerceIn(0f, 0.26f)),
            startY = top,
            endY = top + height,
        ),
        topLeft = topLeft,
        size = boxSize,
        cornerRadius = cr,
    )

    // 6. Radiant internal press GLOW (expands organically on press/release)
    if (glowStrength > 0.01f) {
        val gRad = (max(width, height) * (0.48f + 0.55f * glowSpread.coerceIn(0f, 1f))).coerceAtLeast(24f)
        drawRoundRect(
            brush = Brush.radialGradient(
                0f to Color.White.copy(alpha = (0.28f * glowStrength).coerceIn(0f, 0.42f)),
                0.55f to Color(0xffdbeeff).copy(alpha = (0.11f * glowStrength).coerceIn(0f, 0.22f)),
                1f to Color.Transparent,
                center = anchor,
                radius = gRad,
            ),
            topLeft = topLeft,
            size = boxSize,
            cornerRadius = cr,
        )
    }

    // 7. Anchored fingertip white LIGHT
    if (lightStrength > 0.01f) {
        drawRoundRect(
            brush = Brush.radialGradient(
                0f to Color.White.copy(alpha = (0.42f * lightStrength).coerceIn(0f, 0.56f)),
                0.62f to Color.White.copy(alpha = (0.12f * lightStrength).coerceIn(0f, 0.22f)),
                1f to Color.Transparent,
                center = anchor,
                radius = max(width, height) * 0.72f,
            ),
            topLeft = topLeft,
            size = boxSize,
            cornerRadius = cr,
        )
    }

    // 8. Studio Fresnel rim with diagonal iOS 26 shine + cool-cyan / warm-amber chromatic prism tint
    val rimWidth = min(1.35.dp.toPx(), min(width, height) * 0.14f)
    val rimHalf = rimWidth * 0.5f
    val rimBoost = 1f + pc * 0.20f
    val rimBrush = if (disabled) {
        Brush.linearGradient(
            0f to Color.White.copy(alpha = if (dark) 0.48f else 0.84f),
            0.48f to (if (dark) Color(0xff6b7280) else Color(0xff9ca3af)).copy(alpha = 0.36f),
            1f to Color.White.copy(alpha = if (dark) 0.38f else 0.76f),
            start = Offset(left, top),
            end = Offset(left + width, top + height),
        )
    } else {
        Brush.linearGradient(
            0f to Color.White.copy(alpha = ((if (dark) 0.62f else 0.96f) * rimBoost).coerceIn(0f, 1f)),
            0.22f to Color(0xffbfe4ff).copy(alpha = ((if (dark) 0.40f else 0.68f) * rimBoost).coerceIn(0f, 1f)),
            0.50f to (if (dark) Color.White.copy(alpha = 0.14f) else Color(0xff18263b).copy(alpha = 0.14f)),
            0.78f to Color(0xffffe4c4).copy(alpha = ((if (dark) 0.36f else 0.62f) * rimBoost).coerceIn(0f, 1f)),
            1f to Color.White.copy(alpha = ((if (dark) 0.54f else 0.90f) * rimBoost).coerceIn(0f, 1f)),
            start = Offset(left + width * 0.05f, top),
            end = Offset(left + width * 0.95f, top + height),
        )
    }
    drawRoundRect(
        brush = rimBrush,
        topLeft = Offset(left + rimHalf, top + rimHalf),
        size = Size((width - rimWidth).coerceAtLeast(1f), (height - rimWidth).coerceAtLeast(1f)),
        cornerRadius = CornerRadius((r - rimHalf).coerceAtLeast(0f)),
        style = Stroke(rimWidth),
    )

    // 9. Delicate outer hairline so light-on-light crystal stays crisp
    val hairlineW = 0.65.dp.toPx()
    val hairlineCol = if (dark) Color.White.copy(alpha = 0.15f) else Color(0xff18263b).copy(alpha = 0.11f)
    drawRoundRect(
        color = hairlineCol,
        topLeft = Offset(left + hairlineW * 0.5f, top + hairlineW * 0.5f),
        size = Size((width - hairlineW).coerceAtLeast(1f), (height - hairlineW).coerceAtLeast(1f)),
        cornerRadius = CornerRadius((r - hairlineW * 0.5f).coerceAtLeast(0f)),
        style = Stroke(hairlineW),
    )
}

/**
 * Draws the optical Liquid Glass styling for a unified gooey [Path] (used by ExactLiquidGlassInput on API 26–32).
 */
internal fun DrawScope.drawCompatLiquidGlassPath(
    path: Path,
    width: Float,
    height: Float,
    clear: Boolean,
    tintColor: Color,
    frostCover: Float,
    dark: Boolean,
    hasLiveBackdrop: Boolean,
    anchor: Offset,
    lightStrength: Float,
) {
    val frost = frostCover.coerceIn(0f, 1f)
    // 1. Outside-only soft drop shadow around the unified body + bridge + droplet silhouette
    drawCompatOutsidePathShadow(path = path, boundsWidth = width, boundsHeight = height, dark = dark)

    // 2. Optical frosted glass fill
    val fillBrush = when {
        !clear -> Brush.verticalGradient(
            0f to tintColor.copy(alpha = 0.96f),
            1f to Color(
                red = (tintColor.red * 0.92f).coerceIn(0f, 1f),
                green = (tintColor.green * 0.92f).coerceIn(0f, 1f),
                blue = (tintColor.blue * 0.94f).coerceIn(0f, 1f),
                alpha = 0.98f,
            ),
            startY = 0f,
            endY = height,
        )
        hasLiveBackdrop -> {
            val a = (0.14f + frost * 0.62f).coerceIn(0.12f, 0.84f)
            Brush.verticalGradient(
                0f to (if (dark) Color(0xff1d2029) else Color.White).copy(alpha = a),
                1f to (if (dark) Color(0xff13161e) else Color(0xfff1f4f9)).copy(alpha = (a * 1.04f).coerceAtMost(0.88f)),
                startY = 0f,
                endY = height,
            )
        }
        else -> {
            val a = (0.28f + frost * 0.62f).coerceIn(0.24f, 0.94f)
            Brush.verticalGradient(
                0f to (if (dark) Color(0xff232732) else Color.White).copy(alpha = a),
                1f to (if (dark) Color(0xff151821) else Color(0xffeef2f8)).copy(alpha = (a * 1.03f).coerceAtMost(0.95f)),
                startY = 0f,
                endY = height,
            )
        }
    }
    drawPath(path, fillBrush)

    // 3. Soft overhead specular sheen + chromatic bevel bounce
    drawPath(
        path,
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (dark) 0.12f else 0.28f),
            0.45f to Color.Transparent,
            1f to Color(0xfffff2e4).copy(alpha = if (dark) 0.05f else 0.10f),
            startY = 0f,
            endY = height,
        ),
    )

    // 4. Fingertip press white light
    if (lightStrength > 0.01f) {
        drawPath(
            path,
            Brush.radialGradient(
                0f to Color.White.copy(alpha = (0.36f * lightStrength).coerceIn(0f, 0.48f)),
                1f to Color.Transparent,
                center = anchor,
                radius = max(width, height) * 0.65f,
            ),
        )
    }

    // 5. Studio Fresnel rim flowing seamlessly around the body + liquid neck + droplet
    val rimBrush = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (dark) 0.48f else 0.90f),
        0.30f to Color(0xffc9e6ff).copy(alpha = if (dark) 0.28f else 0.52f),
        0.55f to (if (dark) Color.White.copy(alpha = 0.11f) else Color.Black.copy(alpha = 0.08f)),
        0.82f to Color(0xffffead4).copy(alpha = if (dark) 0.25f else 0.46f),
        1f to Color.White.copy(alpha = if (dark) 0.40f else 0.82f),
        start = Offset(0f, 0f),
        end = Offset(width, height),
    )
    drawPath(path, rimBrush, style = Stroke(1.15.dp.toPx()))

    // 6. Exact OPTICS 0.85dp hairline outline
    val outlineCol = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.13f)
    drawPath(path, outlineCol, style = Stroke(0.85.dp.toPx()))
}
