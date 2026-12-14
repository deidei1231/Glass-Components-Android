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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.animation.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ExactLiquidGlassCheckbox(
    checked: Boolean, onCheckedChange: (Boolean) -> Unit, label: String,
    modifier: Modifier = Modifier, enabled: Boolean = true, accent: Color = Color(0xff087bf8),
) {
    val motion = glassAnimationsEnabled()
    val p by animateFloatAsState(if (checked) 1f else 0f, if (motion) spring(.61f, 425f) else snap(), label = "mark")
    val cap = RoundedCornerShape(9.dp)
    val empty = if (glassIsDark) Color(0xff383b46) else Color(0xffe0e4ec)
    Row(modifier.graphicsLayer { alpha = if (enabled) 1f else .45f }
        .toggleable(checked, enabled, Role.Checkbox, onCheckedChange).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassBackdropBox(Modifier.size(28.dp).graphicsLayer {
            val swell = 1 + .09f * kotlin.math.sin(Math.PI * p).toFloat()
            scaleX = swell
            scaleY = swell
        }.clip(cap), background = {
            Canvas(Modifier.fillMaxSize()) {
                val t = p.coerceIn(0f,1f)
                drawRect(lerp(empty, accent, t))
                val start = Offset(size.width*.25f, size.height*.51f)
                val joint = Offset(size.width*.44f, size.height*.69f)
                val end = Offset(size.width*.76f, size.height*.31f)
                if (t > 0) drawLine(Color.White, start, start + (joint-start)*(t*3).coerceAtMost(1f), 2.6.dp.toPx(), StrokeCap.Round)
                if (t > 1f/3) drawLine(Color.White, joint, joint + (end-joint)*((t*3-1)/2), 2.6.dp.toPx(), StrokeCap.Round)
            }
        }, overlays = {
            Box(Modifier.fillMaxSize().liquidGlassSurface(cap, liquidGlassPreset(LiquidGlassMaterial.CLEAR, glassIsDark)
                .copy(bevelDp = 5.dp, refractionDp = 3.dp, tintStrength = .07f)))
        })
        Text(label, color = GlassInk, fontSize = 15.sp)
    }
}

@Composable
internal fun ExactLiquidGlassBadge(
    text: String, modifier: Modifier = Modifier, accent: Color = Color(0xff185fe2),
    moving: Boolean = true, durationMillis: Int = 3400,
) {
    val animate = moving && glassAnimationsEnabled()
    val flow = if (animate) {
        rememberInfiniteTransition(label = "badge").animateFloat(0f, 1f,
            infiniteRepeatable(tween(durationMillis.coerceAtLeast(500), easing = LinearEasing)), label = "flow")
    } else null
    GlassBackdropBox(modifier.width(92.dp).height(32.dp).clip(CircleShape)
        .clearAndSetSemantics { contentDescription = text }, background = {
        Box(Modifier.fillMaxSize().background(accent)) {
            repeat(if (animate) 2 else 1) { copy ->
                Text(text, Modifier.align(Alignment.Center).fillMaxWidth().graphicsLayer {
                    translationX = if (flow == null) 0f else (copy - flow.value) * size.width
                }, color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }, overlays = {
        Box(Modifier.fillMaxSize().liquidGlassSurface(CircleShape, liquidGlassPreset(LiquidGlassMaterial.CLEAR, glassIsDark)
            .copy(bevelDp = 8.dp, refractionDp = 6.dp, tintStrength = .06f)))
    })
}

internal fun nextAccordionIndex(index: Int, delta: Int, count: Int): Int? =
    (index + delta).takeIf { it in 0 until count }

@Composable
internal fun ExactLiquidGlassAccordion(
    titles: List<String>, expanded: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier,
    tiles: Boolean = false, content: @Composable ColumnScope.(Int) -> Unit,
) {
    val animate = glassAnimationsEnabled()
    val quick = LocalExactGlassTempo.current == ExactGlassTempo.QUICK
    val easing = CubicBezierEasing(.645f, .045f, .355f, 1f)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (tiles) 4.dp else 10.dp)) {
        titles.forEachIndexed { index, title ->
            val open = expanded == index
            val ms = when { !animate -> 0; !quick -> 450; open -> 300; else -> 250 }
            val t by animateFloatAsState(if (open) 1f else 0f, tween(ms, easing = easing), label = "panel")
            ExactLiquidGlassCard(Modifier.fillMaxWidth(if (tiles) 1f else .72f + .28f*t),
                compactShadow = true, tint = .68f, blur = 4.dp, cornerRadius = if (tiles) 18.dp else 26.dp,
                contentPadding = PaddingValues(0.dp)) {
                Row(Modifier.fillMaxWidth().semantics { stateDescription = if (open) "已展开" else "已收起" }
                    .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, role = Role.Button) { onChange(if (open) null else index) }
                    .heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), color = GlassInk, fontWeight = FontWeight.SemiBold)
                    Text(if (open) "×" else "+", color = GlassSecondary, fontSize = 20.sp)
                }
                AnimatedVisibility(open, enter = expandVertically(tween(ms, easing = easing), Alignment.Top) + fadeIn(tween(ms)),
                    exit = shrinkVertically(tween(ms, easing = easing), Alignment.Top) + fadeOut(tween(ms/2))) {
                    Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
                        content(index)
                    }
                }
            }
        }
        if (!tiles && expanded != null) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                for (delta in listOf(-1, 1)) {
                    val target = nextAccordionIndex(expanded, delta, titles.size)
                    Box(Modifier.size(48.dp)
                        .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, enabled = target != null, role = Role.Button) { onChange(target) }
                        .semantics { contentDescription = if (delta < 0) "上一项" else "下一项" },
                        Alignment.Center) {
                        val ink = GlassInk.copy(alpha = if (target == null) .32f else .92f)
                        Canvas(Modifier.size(36.dp).liquidGlassSurface(CircleShape,
                            liquidGlassPreset(LiquidGlassMaterial.CLEAR, glassIsDark))) {
                            val dy = 3.dp.toPx()*delta
                            val dx = 6.dp.toPx()
                            val tip = center + Offset(0f,dy)
                            for (side in listOf(-1,1)) drawLine(ink, center+Offset(side*dx,-dy), tip, 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExactLiquidGlassDialog(
    title: String, onDismiss: () -> Unit, onConfirm: suspend () -> Unit,
    confirmLabel: String = "确定", alert: Boolean = false, valid: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val animate = glassAnimationsEnabled()
    val rise = remember { Animatable(if (animate) 0f else 1f) }
    val density = LocalDensity.current
    var exiting by remember { mutableStateOf(false) }
    fun close() { if (!pending) exiting = true }
    Dialog(onDismissRequest = ::close,
        properties = DialogProperties(dismissOnBackPress = !pending, dismissOnClickOutside = !alert && !pending)) {
        CompositionLocalProvider(LocalDensity provides density) {
            LaunchedEffect(exiting) {
                if (exiting) {
                    if (animate) rise.animateTo(0f, tween(180))
                    onDismiss()
                } else if (animate) rise.animateTo(1f, spring(.64f, 300f))
            }
            val shape = RoundedCornerShape(38.dp)
            val accent = if (alert) Color(0xffe53736) else Color(0xff007aff)
            val dark = glassIsDark
            // A platform Dialog owns a separate window and its own focus, IME and back stack.
            GlassBackdropBox(Modifier.widthIn(max = if (alert) 320.dp else 448.dp).graphicsLayer {
                alpha = rise.value.coerceIn(0f,1f)
                scaleX = .87f + .13f * rise.value
                scaleY = scaleX
                translationY = (1 - rise.value) * 24.dp.toPx()
            }.semantics { paneTitle = title }, background = {
                // A dialog has a separate window. Supply a local, shaded backdrop for its lenses.
                val base = GlassCanvas
                Canvas(Modifier.matchParentSize().clip(shape)) {
                    drawRect(Brush.linearGradient(listOf(base, if (dark) Color(0xff30374a) else Color(0xffd5deea), base)))
                    drawCircle(Brush.radialGradient(listOf(accent.copy(.35f), Color.Transparent),
                        center = Offset(size.width*.82f, size.height), radius = size.width*.56f),
                        size.width*.56f, Offset(size.width*.82f, size.height))
                }
            }, overlays = {
                ExactLiquidGlassCard(Modifier.fillMaxWidth(), compactShadow = true, tint = .68f, blur = 6.dp, cornerRadius = 38.dp,
                    contentPadding = PaddingValues(14.dp)) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 30.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(title, color = GlassInk, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        content()
                        if (failed) Text("操作失败，请重试", color = Color(0xffed5349))
                    }
                    CompositionLocalProvider(LocalGlassCustomTransparency provides false) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                            val buttonSize = ExactGlassButtonSize.LG
                            ExactLiquidGlassButton(::close, Modifier.weight(1f), enabled = !pending && !exiting, label = "取消", size = buttonSize, material = LiquidGlassMaterial.CLEAR, tint = .12f)
                            ExactLiquidGlassButton({
                                if (!pending && valid && !exiting) {
                                    pending = true
                                    failed = false
                                    scope.launch {
                                        try {
                                            onConfirm()
                                            exiting = true
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {
                                            failed = true
                                        } finally { pending = false }
                                    }
                                }
                            }, modifier = Modifier.weight(1f), enabled = valid && !pending && !exiting, label = if (pending) "处理中" else confirmLabel,
                                size = buttonSize, material = LiquidGlassMaterial.CLEAR, tint = .08f,
                                clearContentColor = if (alert) (if (dark) Color(0xffffaba6) else Color(0xffaf101a))
                                    else if (dark) Color(0xffabd8ff) else Color(0xff004dbf))
                        }
                    }
                }
            })
        }
    }
}
