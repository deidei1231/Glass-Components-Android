package com.glasscomponents.android.glass

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.hypot
import kotlin.math.max

internal enum class SweepFrom { Bottom, Left, Center }

internal fun waveDistance(from: SweepFrom, w: Float, h: Float, x: Float, y: Float): Float = when (from) {
    SweepFrom.Left -> w
    SweepFrom.Bottom -> h
    SweepFrom.Center -> hypot(max(x, w-x), max(y, h-y))
}

@RequiresApi(33)
private object SweepLens {
    fun shader(): android.graphics.Shader = RuntimeShader("""
        uniform shader page;
        uniform float2 size;
        uniform float2 origin;
        uniform float radius;
        uniform float band;
        uniform float mode;
        half4 main(float2 pos) {
            float2 v = pos - origin;
            float d = length(v);
            float2 n = v / max(d, 0.001);
            if (mode < 1.5) {
                n = mode < 0.5 ? float2(0.,-1.) : float2(1.,0.);
                d = dot(v,n);
            }
            if (abs(d - radius) > band) return page.eval(pos);
            float u = (d - radius) / band;
            float mask = 1.0 - smoothstep(0.0, 1.0, abs(u));
            float2 bend = n * (0.31 * band * mask * (1.0 - u));
            float2 p = clamp(pos - bend, float2(0.5), size - 0.5);
            half4 c = page.eval(p);
            float2 split = n * mask * 4.0;
            c.r = page.eval(clamp(p - split, float2(0.5), size - 0.5)).r;
            c.b = page.eval(clamp(p + split, float2(0.5), size - 0.5)).b;
            half4 blur = (page.eval(p + split) + page.eval(p - split)) * 0.5;
            return mix(c, blur, 0.30 * mask);
        }
    """)
}

// The target page stays composed when the wave finishes. No delayed navigation callback.
@Composable
internal fun <T : Any> ExactLiquidGlassSweep(
    page: T, modifier: Modifier = Modifier, from: SweepFrom = SweepFrom.Bottom,
    center: Offset = Offset(.5f, .5f), pull: () -> Float = { 0f },
    color: Color = Color(0xff38c9ff), content: @Composable (T) -> Unit,
) {
    val motion = glassAnimationsEnabled()
    var previous by remember { mutableStateOf(page) }
    val progress = remember { Animatable(0f) }
    val running = page != previous && motion
    val shader = remember {
        if (Build.VERSION.SDK_INT >= 33 && !Build.HARDWARE.contains("ranchu") && !Build.MODEL.contains("sdk_gphone")) runCatching { SweepLens.shader() }.getOrNull() else null
    }
    LaunchedEffect(page, motion) {
        if (running) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(1280, easing = CubicBezierEasing(.42f,0f,.26f,1f)))
        }
        previous = page
        progress.snapTo(0f)
    }
    BoxWithConstraints(modifier.clip(RoundedCornerShape(0.dp))) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val origin = when (from) {
            SweepFrom.Center -> Offset(w * center.x.coerceIn(0f,1f), h * center.y.coerceIn(0f,1f))
            SweepFrom.Left -> Offset(0f, h/2)
            SweepFrom.Bottom -> Offset(w/2, h)
        }
        val reach = waveDistance(from, w, h, origin.x, origin.y)
        val band = (minOf(w,h)*.18f).coerceAtLeast(1f)
        fun radius() = (reach + band*2) * progress.value - band
        Box(Modifier.fillMaxSize().graphicsLayer {
            val lean = if (motion) pull().coerceIn(0f,1f) else 0f
            scaleX = 1f + lean*.064f
            scaleY = scaleX
            translationX = lean * size.width * .03f
            translationY = lean * size.height * .024f
            renderEffect = if (running && Build.VERSION.SDK_INT >= 33 && shader != null) {
                shader as RuntimeShader
                shader.setFloatUniform("size", w, h)
                shader.setFloatUniform("origin", origin.x, origin.y)
                shader.setFloatUniform("radius", radius())
                shader.setFloatUniform("band", band)
                shader.setFloatUniform("mode", from.ordinal.toFloat())
                android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "page").asComposeRenderEffect()
            } else null
        }) {
            val pages = if (running) listOf(previous, page) else listOf(page)
            for (item in pages) key(item) {
                val semantics = if (item == page) Modifier else Modifier.clearAndSetSemantics {}
                Box(Modifier.fillMaxSize().then(semantics).drawWithContent {
                    if (!running || item != page) { drawContent(); return@drawWithContent }
                    val r = radius()
                    if (r <= 0f) return@drawWithContent
                    when (from) {
                        SweepFrom.Center -> clipPath(Path().apply { addOval(Rect(origin, r)) }) { this@drawWithContent.drawContent() }
                        SweepFrom.Left -> clipRect(right = r) { this@drawWithContent.drawContent() }
                        SweepFrom.Bottom -> clipRect(top = h-r) { this@drawWithContent.drawContent() }
                    }
                }) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        if (running && item == previous && shader == null) {
                            val bend = kotlin.math.sin(progress.value * Math.PI).toFloat()
                            scaleX = 1f + .055f*bend
                            scaleY = scaleX
                            translationY = -.024f * h * bend
                        }
                    }) { content(item) }
                }
            }
        }
        if (running) {
            Canvas(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) {}
                .clearAndSetSemantics {}) {
                val r = radius()
                val colors = listOf(Color.Transparent, color.copy(.24f), Color.White.copy(.84f), color.copy(.56f), Color.Transparent)
                val stops = floatArrayOf(0f,.41f,.5f,.57f,1f)
                val ramp = Array(colors.size) { stops[it] to colors[it] }
                when (from) {
                    SweepFrom.Center -> if (r > 0f) {
                        val brush = Brush.radialGradient(*Array(colors.size) { (r-band+2*band*stops[it]).coerceAtLeast(0f)/(r+band) to colors[it] }, center = origin, radius = r+band)
                        drawCircle(brush, r, origin, style = Stroke(2*band))
                    }
                    SweepFrom.Left -> drawLine(Brush.horizontalGradient(*ramp, startX = r-band, endX = r+band),
                        Offset(r,0f), Offset(r,h), 2*band)
                    SweepFrom.Bottom -> drawLine(Brush.verticalGradient(*ramp, startY = h-r-band, endY = h-r+band),
                        Offset(0f,h-r), Offset(w,h-r), 2*band)
                }
            }
        }
    }
}
