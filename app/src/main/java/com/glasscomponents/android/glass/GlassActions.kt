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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import android.os.Build
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateFloat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal enum class GlassActionPhase { Idle, Pending, Success, Error }

internal class GlassActionState {
    var phase by mutableStateOf(GlassActionPhase.Idle)
        private set
    val ready get() = phase == GlassActionPhase.Idle || phase == GlassActionPhase.Error
    fun begin(): Boolean {
        if (!ready) return false
        phase = GlassActionPhase.Pending
        return true
    }
    fun complete(success: Boolean) {
        if (phase == GlassActionPhase.Pending) phase = if (success) GlassActionPhase.Success else GlassActionPhase.Error
    }
}

@Composable
private fun rememberAction(
    resetKey: Any?, onError: (Throwable) -> Unit, action: suspend () -> Unit,
): Pair<GlassActionState, () -> Unit> = key(resetKey) {
    val state = remember { GlassActionState() }
    val scope = rememberCoroutineScope()
    val perform by rememberUpdatedState(action)
    val failed by rememberUpdatedState(onError)
    val start: () -> Unit = {
        if (state.begin()) scope.launch {
            try {
                perform()
                state.complete(true)
            } catch (e: CancellationException) {
                state.complete(false)
                throw e
            } catch (e: Exception) {
                state.complete(false)
                failed(e)
            }
        }
    }
    state to start
}

// The outline and the hit targets use the same separation, including during a reversal.
@Composable
internal fun Modifier.glassDropSurface(separation: Float, count: Int, tint: Color, tinted: Boolean = false): Modifier {
    val dark = glassIsDark
    val surface = GlassCanvas
    val backdrop = LocalGlassBackdrop.current
    val cover = if (tinted) .98f else resolveGlassTint(.74f)
    val layer = rememberGraphicsLayer()
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) LiquidGlassGooeyApi33.createShader() else null }
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    return onGloballyPositioned { coords = it }.drawBehind {
        val w = size.width
        val h = size.height
        if (w <= 1 || h <= 1) return@drawBehind
        val p = separation.coerceIn(0f, 1f)
        val step = h * ExactGlassInputMath.APART * p
        val right = (w - count * step).coerceAtLeast(h)
        val k = ExactGlassInputMath.dropletBridgePx(h, step, p, 0f)
        val src = backdrop?.coordinates?.value
        val dst = coords
        if (Build.VERSION.SDK_INT >= 33 && shader != null && src != null && dst != null &&
            src.isAttached && dst.isAttached && src.findRootCoordinates() === dst.findRootCoordinates()) {
            fun drop(n: Int) = floatArrayOf(right - h/2 + step*n, h/2, if (n <= count) h/2 else 0f, k)
            val effect = LiquidGlassGooeyApi33.createEffect(shader, w, h, 0f, 0f, right, h, h/2,
                drop(1), drop(2), drop(3), h*.2f, .25f, tint, cover, .8f, dark, 0f, 3.dp.toPx())
            if (effect != null) {
                val origin = src.localPositionOf(dst, Offset.Zero)
                layer.renderEffect = effect
                layer.record {
                    drawRect(surface)
                    translate(-origin.x, -origin.y) { drawLayer(backdrop.layer) }
                }
                drawLayer(layer)
                return@drawBehind
            }
        }
        val outline = LiquidGlassGooeyPathCompat.buildPath(w, h, w-right, k, p > 0f && count > 0)
        for (i in 1 until count) {
            if (step < .5f) break
            val x = right - h/2 + step*i
            val drop = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(x, h/2), h/2)) }
            outline.op(outline, drop, PathOperation.Union)
        }
        layer.renderEffect = null
        val live = drawCompatOpticalPathBackdrop(backdrop, layer, dst, surface, outline, w, h, 3.dp.toPx(), 1.04f)
        drawCompatLiquidGlassPath(outline, w, h, !tinted, tint, cover, dark, live, Offset(w/2,h/2), 0f)
    }
}

@Composable
private fun ActionMark(phase: GlassActionPhase, color: Color) {
    if (phase == GlassActionPhase.Pending && glassAnimationsEnabled()) {
        CircularProgressIndicator(Modifier.size(20.dp), color = color, strokeWidth = 2.dp)
    } else {
        val symbol = when (phase) {
            GlassActionPhase.Success -> "✓"
            GlassActionPhase.Pending -> "…"
            else -> "→"
        }
        Text(symbol, color = color, fontSize = 21.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ExactLiquidGlassActionButton(
    label: String, modifier: Modifier = Modifier, resetKey: Any? = Unit,
    pendingLabel: String = "处理中", successLabel: String = "已完成", errorLabel: String = "重试",
    onError: (Throwable) -> Unit = {}, onAction: suspend () -> Unit,
) {
    val (state, start) = rememberAction(resetKey, onError, onAction)
    val animate = glassAnimationsEnabled()
    val gap by animateFloatAsState(if (state.ready) 1f else 0f,
        if (animate) spring(.72f, if (state.ready) 100f else 240f) else snap(), label = "merge")
    val text = when (state.phase) {
        GlassActionPhase.Idle -> label
        GlassActionPhase.Pending -> pendingLabel
        GlassActionPhase.Success -> successLabel
        GlassActionPhase.Error -> errorLabel
    }
    val color = Color(0xff0a6cff)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val width = measurer.measure(text, androidx.compose.ui.text.TextStyle(
        fontSize = 15.sp, fontWeight = FontWeight.SemiBold), maxLines = 1).size.width
    val labelWidth by animateDpAsState(with(density) { width.toDp() + 6.dp },
        if (animate) tween(300) else snap(), label = "action-width")
    val pulse = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    val success = state.phase == GlassActionPhase.Success
    LaunchedEffect(success, animate) {
        check.snapTo(0f)
        pulse.snapTo(0f)
        if (success) {
            if (!animate) check.snapTo(1f)
            else {
                check.animateTo(1f, tween(480))
                pulse.animateTo(1f, tween(135))
                pulse.animateTo(0f, tween(480))
            }
        }
    }
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && animate) 1f else 0f, tween(95), label = "action-press")
    val separation = gap.coerceIn(0f, 1f)
    Box(modifier.width(labelWidth + 66.dp + 42.dp * separation).height(48.dp)
        .graphicsLayer {
            scaleX = 1f + pulse.value * .06f - press * .025f
            scaleY = 1f + pulse.value * .09f - press * .025f
        }
        .clearAndSetSemantics {
            role = Role.Button
            liveRegion = LiveRegionMode.Polite
            contentDescription = text
            if (state.ready) onClick { start(); true } else disabled()
        }
        .clickable(interaction, null, enabled = state.ready, role = Role.Button, onClick = start)
        .glassDropSurface(separation, 1, color, tinted = true)
        .drawBehind {
            if (pulse.value > 0f) drawRoundRect(Brush.radialGradient(listOf(
                Color.White.copy(.35f * pulse.value), Color.Transparent), center, size.width / 2),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2))
        }) {
        Box(Modifier.fillMaxSize().padding(start = 24.dp, end = 42.dp + 42.dp * separation)
            .clipToBounds(), Alignment.Center) {
            ExactLiquidGlassSwapText(text, Color.White, 15f)
        }
        Box(Modifier.align(Alignment.CenterEnd).size(48.dp).offset(x = (-3).dp * (1f - separation)),
            Alignment.Center) {
            if (state.phase == GlassActionPhase.Pending) ActionMark(state.phase, Color.White)
            else Canvas(Modifier.size(18.dp)) {
                val u = size.width/24f
                val path = Path()
                if (success) {
                    val p = check.value
                    path.moveTo(4.5f*u,12.75f*u)
                    val a = (p/.35f).coerceAtMost(1f)
                    path.lineTo((4.5f + 6*a)*u, (12.75f+6*a)*u)
                    val b = ((p-.35f)/.65f).coerceAtLeast(0f)
                    if (b > 0f) path.lineTo((10.5f+9*b)*u,(18.75f-13.5f*b)*u)
                } else {
                    path.moveTo(4*u,12*u)
                    path.lineTo(18*u,12*u)
                    path.moveTo(11*u,5*u)
                    path.lineTo(18*u,12*u)
                    path.lineTo(11*u,19*u)
                }
                drawPath(path, Color.White, style = Stroke(if (success) 2.5f*u else 2*u,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}

internal fun confirmSlide(progress: Float, threshold: Float, released: Boolean, speedDpPerSecond: Float = 0f): Boolean =
    progress >= 1f || (released && (progress >= threshold.coerceIn(.05f, 1f) ||
        (progress >= .5f && speedDpPerSecond >= 600f)))

// Measure from the fixed track, including the final UP event if Android coalesces MOVE events.
internal fun slidePosition(pointer: Float, grab: Float, travel: Float): Float =
    ((pointer - grab) / travel.coerceAtLeast(1f)).coerceIn(0f, 1f)

@Composable
internal fun ExactLiquidGlassSlideToConfirm(
    label: String, modifier: Modifier = Modifier, threshold: Float = .9f, resetKey: Any? = Unit,
    mirror: Color? = null, onPull: (Float) -> Unit = {}, onError: (Throwable) -> Unit = {},
    pendingLabel: String = "确认中", successLabel: String = "已确认", errorLabel: String = "请重新滑动",
    onConfirm: suspend () -> Unit,
) {
    val (state, start) = rememberAction(resetKey, onError, onConfirm)
    var drag by remember(resetKey) { mutableStateOf<Float?>(null) }
    val animate = glassAnimationsEnabled()
    val resting by animateFloatAsState(drag ?: if (state.ready) 0f else 1f,
        if (animate && drag == null) spring(.72f, 270f) else snap(), label = "return")
    val x = (drag ?: resting).coerceIn(0f,1f)
    val tail by animateFloatAsState(x, if (animate) spring(.8f, 289f) else snap(), label = "tail")
    var touching by remember(resetKey) { mutableStateOf(false) }
    val held by animateFloatAsState(if (touching) 1f else 0f,
        if (animate) spring(.62f, 340f) else snap(), label = "grip")
    val collapse by animateFloatAsState(if (state.ready) 0f else 1f,
        if (animate) tween(300) else snap(), label = "ring")
    val pull by rememberUpdatedState(onPull)
    SideEffect { pull(if (state.ready) x else 0f) }
    val text = when (state.phase) {
        GlassActionPhase.Pending -> pendingLabel
        GlassActionPhase.Success -> successLabel
        GlassActionPhase.Error -> errorLabel
        else -> label
    }
    val fill = if (mirror == null) Color(0xff3291ff) else if (glassIsDark) Color.White else Color(0xff171717)
    val mark = if (mirror != null && glassIsDark) Color(0xff171717) else Color.White
    val landed by animateFloatAsState(if (state.phase == GlassActionPhase.Success) 1f else 0f,
        if (animate) tween(520) else snap(), label = "slide-landing")
    BoxWithConstraints(modifier.fillMaxWidth()
        .clearAndSetSemantics {
            role = Role.Button
            contentDescription = text
            liveRegion = LiveRegionMode.Polite
            if (state.ready) onClick { start(); true } else disabled()
        }, contentAlignment = Alignment.CenterStart) {
        // Match the 96 / 88 / 4 hero proportions, scaling down on narrow hosts.
        val height = (maxWidth * .34f).coerceIn(56.dp, 96.dp)
        val travel = (maxWidth - height).coerceAtLeast(0.dp)
        val length = with(LocalDensity.current) { travel.toPx().coerceAtLeast(1f) }
        val shimmer = if (animate && state.ready && drag == null) {
            val cycle = rememberInfiniteTransition(label = "slide")
            cycle.animateFloat(-.4f, 1.4f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "glint")
        } else null
        val latestStart by rememberUpdatedState(start)
        val currentX by rememberUpdatedState(x)
        val track = Modifier.fillMaxWidth().height(height).pointerInput(length, height, threshold, state, state.ready) {
            if (!state.ready) return@pointerInput
            val diameter = height.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                val grab = down.position.x - length * currentX
                if (grab !in 0f..diameter) return@awaitEachGesture
                val velocity = VelocityTracker()
                velocity.addPosition(down.uptimeMillis, down.position)
                val slop = viewConfiguration.touchSlop
                touching = true
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed) break
                        velocity.addPosition(change.uptimeMillis, change.position)
                        val displacement = change.position - down.position
                        if (drag == null) {
                            if (kotlin.math.abs(displacement.y) > maxOf(slop, kotlin.math.abs(displacement.x))) break
                            if (kotlin.math.abs(displacement.x) < slop) {
                                if (!change.pressed) break
                                continue
                            }
                        }
                        change.consume()
                        val next = slidePosition(change.position.x, grab, length)
                        drag = next
                        val speed = if (change.pressed) 0f else velocity.calculateVelocity().x / density
                        if (confirmSlide(next, threshold, !change.pressed, speed)) {
                            latestStart()
                            break
                        }
                        if (!change.pressed) break
                    }
                } finally {
                    touching = false
                    drag = null
                }
            }
        }
        val dark = glassIsDark
        val idleInk = if (dark) Color.White else Color(0xff19191c)
        val font = (height.value * .21f).coerceIn(15f, 20f).sp
        val textInset = Modifier.fillMaxSize().padding(start = height, end = 8.dp)
        GlassBackdropBox(track, background = {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.height / 2
                val start = length * collapse
                val cx = r + x * length
                val swell = size.height * .043f * held
                val bed = if (dark) Color.White.copy(.10f) else Color.Black.copy(.06f)
                drawRoundRect(bed, Offset(start, 0f), androidx.compose.ui.geometry.Size(size.width-start, size.height),
                    androidx.compose.ui.geometry.CornerRadius(r))
                if (swell > 0f) {
                    val reach = minOf(r * 1.35f, cx, size.width-cx)
                    val membrane = Path().apply {
                        moveTo(cx-reach, 0f)
                        cubicTo(cx-reach*.4f, 0f, cx-reach*.4f, -swell, cx, -swell)
                        cubicTo(cx+reach*.4f, -swell, cx+reach*.4f, 0f, cx+reach, 0f)
                        close()
                    }
                    drawPath(membrane, bed)
                    scale(1f, -1f, center) { drawPath(membrane, bed) }
                }
            }
            if (state.ready) Box(textInset, Alignment.Center) {
                Text(text, color = idleInk.copy(.52f), fontSize = font, fontWeight = FontWeight.Medium, maxLines = 1)
                if (shimmer != null) Text(text, Modifier.graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                }.drawWithContent {
                    val at = size.width * shimmer.value
                    val half = 32.dp.toPx()
                    drawContent()
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, idleInk, Color.Transparent),
                        at-half, at+half), blendMode = androidx.compose.ui.graphics.BlendMode.SrcIn)
                }, color = idleInk, fontSize = font, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            Canvas(Modifier.fillMaxSize()) {
                val inset = 4.dp.toPx()
                val r = size.height/2 - inset
                val cx = size.height/2 + length*x
                val start = inset + length*collapse
                val lag = ((x-tail)*length).coerceIn(0f, r*1.8f)
                val end = (cx-lag).coerceAtLeast(start+r)
                val opacity = if (state.ready) (x*length / (r*.5f)).coerceIn(0f, 1f) else 1f
                val paint = fill.copy(alpha = opacity)
                drawRoundRect(paint, Offset(start,inset), androidx.compose.ui.geometry.Size(end-start+r,2*r),
                    androidx.compose.ui.geometry.CornerRadius(r))
                if (cx > end) {
                    val pinch = minOf(lag*.2f, r*.74f)
                    val neck = Path().apply {
                        moveTo(end,inset)
                        cubicTo(end+lag*.4f,inset,cx-lag*.4f,inset+pinch,cx,inset+pinch)
                        lineTo(cx,size.height-inset-pinch)
                        cubicTo(cx-lag*.4f,size.height-inset-pinch,end+lag*.4f,size.height-inset,end,size.height-inset)
                        close()
                    }
                    drawPath(neck, paint)
                }
            }
            if (state.ready) Box(Modifier.drawWithContent {
                val boundary = size.height - 4.dp.toPx() + length * minOf(tail,x)
                clipRect(right = boundary) { this@drawWithContent.drawContent() }
            }.then(textInset), Alignment.Center) {
                Text(text, color = mark.copy(alpha = 1f - .8f * held.coerceIn(0f, 1f)), fontSize = font, fontWeight = FontWeight.Medium, maxLines = 1)
            } else Text(text, Modifier.align(Alignment.CenterEnd).padding(end = height + 10.dp)
                .graphicsLayer { alpha = collapse }, color = GlassInk, fontSize = font, fontWeight = FontWeight.Medium)
        }, overlays = {
            val scene = LocalGlassBackdrop.current
            val surface = GlassCanvas
            val lens = rememberGraphicsLayer()
            val shader = remember { if (Build.VERSION.SDK_INT >= 33) LiquidGlassExactLensApi33.createShader() else null }
            Box(Modifier.size(height).padding(4.dp).graphicsLayer {
                translationX = x * length
                val stretch = (kotlin.math.abs(tail-x)*3f).coerceAtMost(1f)
                val pop = kotlin.math.sin(landed * Math.PI).toFloat() * .1f
                scaleX = 1f + held*.12f + stretch*.20f + pop
                scaleY = 1f + held*.12f - stretch*.12f + pop
                shape = CircleShape
                clip = true
                shadowElevation = 5.dp.toPx()
            }.drawBehind {
                val grip = held.coerceIn(0f, 1f)
                val radius = size.minDimension / 2f
                val left = x * length + 4.dp.toPx()
                val top = 4.dp.toPx()
                val frost = .56f * (1f - grip)
                // Restrict sampling to the thumb. The same optical shader renders tabs and switches.
                if (state.phase == GlassActionPhase.Success) {
                    drawCircle(fill)
                    drawCircle(Brush.radialGradient(listOf(Color.White.copy(.45f * (1f-landed)), Color.Transparent)))
                } else {
                    val effect = if (Build.VERSION.SDK_INT >= 33 && shader != null && scene != null) {
                        LiquidGlassExactLensApi33.createEffect(
                            shader, size.width, size.height, center.x, center.y, radius, radius, radius,
                            density, grip, true, frost, surface, Color.White, Color(0xffcad1df),
                            dark = dark, refractOverride = 8f + 24f*grip, bevelOverride = 43f,
                            dispersion = .08f, magnification = .16f*grip)
                    } else null
                    if (effect != null && scene != null) {
                        lens.renderEffect = effect
                        lens.record {
                            drawRect(surface)
                            translate(-left, -top) { drawLayer(scene.layer) }
                        }
                        drawLayer(lens)
                    } else {
                        var sampled = false
                        translate(-left, -top) {
                            sampled = drawCompatOpticalRoundRectBackdrop(scene, lens, surface,
                                left, top, size.width, size.height, radius, dark, 0f,
                                1f + .16f * grip, 1.24f, radius * .24f, grip, isLocalBackdrop = true)
                        }
                        if (!sampled) drawCircle(surface)
                        drawCompatLiquidGlassSurface(0f, 0f, size.width, size.height, radius, true,
                            Color.White, frost, dark, press = grip, hasLiveBackdrop = sampled, drawShadow = false)
                    }
                    if (mirror != null) {
                        val light = mirror.copy(alpha = .25f + .6f * grip)
                        drawCircle(Brush.verticalGradient(listOf(light, Color.Transparent, Color.Transparent)),
                            radius*.94f, style = Stroke(radius*.11f))
                    }
                    drawCircle(Color.White.copy(.83f), radius - .8.dp.toPx(), style = Stroke(1.dp.toPx()))
                    if (grip > 0f && x > .05f) drawCircle(Brush.radialGradient(listOf(
                        fill.copy(.86f*grip), Color.Transparent), radius = radius*.67f))
                }
            }, Alignment.Center) {
                if (state.ready) Canvas(Modifier.size(height / 3)) {
                    val u = size.width / 24f
                    val chevron = Path().apply {
                        moveTo(9.5f*u,5.5f*u)
                        lineTo(16f*u,12f*u)
                        lineTo(9.5f*u,18.5f*u)
                    }
                    drawPath(chevron, if (x > .05f && held > .4f) mark else Color(0xff17171c),
                        style = Stroke(2.25f*u, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            join = androidx.compose.ui.graphics.StrokeJoin.Round))
                } else if (state.phase == GlassActionPhase.Pending) ActionMark(state.phase, Color(0xff51596a))
                else Canvas(Modifier.size(height / 3)) {
                    val u = size.width / 24f
                    val path = Path().apply {
                        moveTo((9.5f-5f*landed)*u, (5.5f+7.25f*landed)*u)
                        lineTo((16f-5.5f*landed)*u, (12f+6.75f*landed)*u)
                        lineTo((9.5f+10f*landed)*u, (18.5f-13.25f*landed)*u)
                    }
                    drawPath(path, mark, style = Stroke(2.25f*u, cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round))
                }
            }
        })
    }
}
