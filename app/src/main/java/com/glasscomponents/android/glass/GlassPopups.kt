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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity

// Keep overlays in the same Compose root so the card can sample the live backdrop.
private typealias Overlay = @Composable () -> Unit
private val LocalOverlays = staticCompositionLocalOf<MutableList<Overlay>?> { null }

@Composable
internal fun GlassOverlayHost(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val layers = remember { mutableStateListOf<Overlay>() }
    CompositionLocalProvider(LocalOverlays provides layers) {
        Box(modifier) {
            content()
            layers.forEach { layer -> key(layer) { layer() } }
        }
    }
}

@Composable
internal fun GlassOverlay(content: Overlay) {
    val layers = checkNotNull(LocalOverlays.current) { "Wrap the screen in GlassOverlayHost" }
    val current = rememberUpdatedState(content)
    DisposableEffect(layers) {
        val render: Overlay = { current.value() }
        layers.add(render)
        onDispose { layers.remove(render) }
    }
}

internal enum class GlassOpening { Stretch, Center, Above, Below, Left, Right }

internal fun glassPanelPosition(a: IntRect, panel: IntSize, area: IntSize, gap: Int, mode: GlassOpening): IntOffset {
    val below = area.height - a.bottom - gap
    val above = a.top - gap
    val up = when (mode) {
        GlassOpening.Above -> above >= panel.height || above > below
        else -> below < panel.height && above > below
    }
    val x = when (mode) {
        GlassOpening.Left -> if (a.left >= panel.width + gap) a.left - gap - panel.width else a.right + gap
        GlassOpening.Right -> if (area.width - a.right >= panel.width + gap) a.right + gap else a.left - gap - panel.width
        else -> a.center.x - panel.width / 2
    }
    val y = when (mode) {
        GlassOpening.Center, GlassOpening.Left, GlassOpening.Right -> a.center.y - panel.height / 2
        else -> if (up) a.top - gap - panel.height else a.bottom + gap
    }
    return IntOffset(x.coerceIn(0, (area.width - panel.width).coerceAtLeast(0)),
        y.coerceIn(0, (area.height - panel.height).coerceAtLeast(0)))
}

@Composable
private fun FloatingGlass(
    mode: GlassOpening,
    modifier: Modifier,
    trigger: @Composable (() -> Unit) -> Unit,
    panelWidth: Dp = 264.dp,
    content: @Composable ColumnScope.(() -> Unit) -> Unit,
) {
    var anchor by remember { mutableStateOf(IntRect.Zero) }
    var open by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val restore = remember { FocusRequester() }
    val animate = glassAnimationsEnabled()
    val quick = LocalExactGlassTempo.current == ExactGlassTempo.QUICK
    val stretch = mode == GlassOpening.Stretch
    val close = { open = false }
    LaunchedEffect(open) {
        val target = if (open) 1f else 0f
        if (!animate) progress.snapTo(target)
        else if (quick) progress.animateTo(target, tween(if (open) 250 else 200))
        else progress.animateTo(target, spring(if (open) .73f else .9f, if (open) 288f else 470f))
    }
    Box(modifier.onGloballyPositioned {
        anchor = IntRect(it.positionInRoot().round(), it.size)
    }.focusRequester(restore).onPreviewKeyEvent {
        if (!open && it.type == KeyEventType.KeyUp && it.key in listOf(Key.Enter, Key.Spacebar, Key.DirectionDown)) {
            open = true
            true
        } else false
    }.focusable().graphicsLayer { if (!stretch) alpha = ExactGlassMenuMath.triggerLabelAlpha(progress.value) }) {
        trigger { open = true }
    }
    if (!open && progress.value == 0f) return
    DisposableEffect(Unit) { onDispose { if (!open) restore.requestFocus() } }
    GlassOverlay {
        BackHandler { close() }
        val focus = remember { FocusRequester() }
        val density = LocalDensity.current
        var origin by remember { mutableStateOf(IntOffset.Zero) }
        var panel by remember { mutableStateOf(IntSize.Zero) }
        val p = progress.value
        Box(Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = close,
        ).clearAndSetSemantics {})
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(12.dp).onGloballyPositioned { origin = it.positionInRoot().round() }) {
            val a = anchor.translate(-origin)
            val pos = glassPanelPosition(a, panel, IntSize(constraints.maxWidth, constraints.maxHeight),
                with(density) { 12.dp.roundToPx() }, mode)
            val pivotX = a.center.x - pos.x - panel.width / 2f
            val pivotY = a.center.y - pos.y - panel.height / 2f
            val tint = if (glassIsDark) Color(0xff333642) else Color.White
            val down = pos.y >= a.bottom
            val edge = if (down) a.bottom else a.top
            val join = if (down) pos.y else pos.y + panel.height
            if (stretch && p > 0f && p < .92f && panel.height > 0) {
                Canvas(Modifier.matchParentSize()) {
                    val y = edge.toFloat()
                    val x = a.center.x.toFloat()
                    val h = (join - edge) * p + (if (down) 3 else -3).dp.toPx()
                    val w = minOf(a.width, panel.width) * .34f * (1f - p)
                    val path = Path().apply {
                        moveTo(x-w,y)
                        cubicTo(x,y+h*.45f,x,y+h*.55f,x-w,y+h)
                        lineTo(x+w,y+h)
                        cubicTo(x,y+h*.55f,x,y+h*.45f,x+w,y)
                        this.close()
                    }
                    drawPath(path, tint.copy(alpha = .85f))
                }
            }
            ExactLiquidGlassCard(
                modifier = Modifier.width(panelWidth).heightIn(max = maxHeight)
                    .onSizeChanged { panel = it }.absoluteOffset { pos }
                    .graphicsLayer {
                        alpha = if (panel.height == 0) 0f else (p * 5).coerceIn(0f,1f)
                        translationX = pivotX * (1 - p)
                        translationY = (if (stretch) (edge - join).toFloat() else pivotY) * (1 - p)
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, if (!stretch) .5f else if (down) 0f else 1f)
                        scaleX = 1f + (a.width / size.width.coerceAtLeast(1f) - 1f) * (1 - p)
                        scaleY = if (stretch) p.coerceAtLeast(.01f) else 1f + (a.height / size.height.coerceAtLeast(1f) - 1f) * (1 - p)
                    }
                    .focusRequester(focus).onPreviewKeyEvent {
                        if (it.key == Key.Escape && it.type == KeyEventType.KeyUp) { close(); true } else false
                    }.focusable().clickable(remember { MutableInteractionSource() }, null) {},
                compactShadow = true, tint = .94f, blur = 6.dp, cornerRadius = 24.dp, contentPadding = PaddingValues(8.dp),
            ) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).graphicsLayer {
                    alpha = ExactGlassMenuMath.contentAlpha(p)
                }) { content(close) }
            }
            if (!open) Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) {})
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }
}

internal data class GlassChoice(val label: String, val enabled: Boolean = true)

@Composable
internal fun ExactLiquidGlassSelect(
    options: List<GlassChoice>, selected: Int?, onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier, placeholder: String = "请选择",
) {
    FloatingGlass(GlassOpening.Stretch, modifier, { show ->
        val ink = GlassInk
        ExactLiquidGlassCard(Modifier.width(236.dp).clickable(role = Role.Button, onClick = show),
            compactShadow = true, tint = .85f, cornerRadius = 28.dp,
            contentPadding = PaddingValues(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                val value = selected?.let { options.getOrNull(it)?.label }
                Text(value ?: placeholder, Modifier.weight(1f), color = if (value == null) GlassSecondary else ink,
                    fontSize = 15.sp, lineHeight = 20.sp)
                Canvas(Modifier.size(16.dp)) {
                    val r = 4.dp.toPx()
                    for (sign in listOf(-1,1)) for (side in listOf(-1,1)) {
                        drawLine(ink, center + Offset(r*side, sign*2.dp.toPx()),
                            center + Offset(0f, sign*5.dp.toPx()), 1.6.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
            }
        }
    }, panelWidth = 236.dp) { close ->
        options.forEachIndexed { index, choice ->
            GlassListRow(choice.label, choice.enabled, selected = index == selected) {
                close()
                onSelect(index)
            }
        }
    }
}

@Composable
internal fun GlassListRow(
    label: String, enabled: Boolean = true, detail: String = "", selected: Boolean? = null,
    destructive: Boolean = false, action: () -> Unit,
) {
    val color = if (destructive) Color(0xffef4545) else GlassInk
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(if (selected == true) Color(0x26007aff) else Color.Transparent)
        .semantics { if (selected != null) this.selected = selected }
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = color.copy(alpha = if (enabled) 1f else .38f), fontSize = 15.sp)
        if (detail.isNotEmpty()) Text(detail, color = GlassMuted, fontSize = 12.sp)
        if (selected == true) Text("  ✓", color = Color(0xff1686ff), fontWeight = FontWeight.Bold)
    }
}

internal data class GlassCommand(
    val label: String,
    val group: String? = null,
    val shortcut: String = "",
    val checked: Boolean? = null,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val children: List<GlassCommand> = emptyList(),
    val action: () -> Unit = {},
)

@Composable
internal fun ExactLiquidGlassDropdownMenu(
    items: List<GlassCommand>, modifier: Modifier = Modifier, opening: GlassOpening = GlassOpening.Stretch,
    trigger: @Composable (() -> Unit) -> Unit,
) = FloatingGlass(opening, modifier, trigger) { close -> CommandList(items, close) }

@Composable
internal fun ExactLiquidGlassMenu(
    items: List<GlassCommand>, modifier: Modifier = Modifier, opening: GlassOpening = GlassOpening.Below,
    trigger: @Composable (() -> Unit) -> Unit,
) = FloatingGlass(opening, modifier, trigger) { close -> CommandList(items, close) }

@Composable
private fun CommandList(items: List<GlassCommand>, close: () -> Unit) {
    var path by remember { mutableStateOf(emptyList<Int>()) }
    val current = path.fold(items) { list, index -> list.getOrNull(index)?.children.orEmpty() }
    val back = { path = path.dropLast(1) }
    BackHandler(path.isNotEmpty(), back)
    if (path.isNotEmpty()) GlassListRow("‹  返回", action = back)
    current.forEachIndexed { index, entry ->
        entry.group?.let { Text(it, Modifier.padding(12.dp, 6.dp), color = GlassMuted, fontSize = 12.sp) }
        GlassListRow(entry.label, entry.enabled, if (entry.children.isEmpty()) entry.shortcut else "›",
            entry.checked, entry.destructive) {
            if (entry.children.isNotEmpty()) path = path + index
            else { close(); entry.action() }
        }
    }
}

@Composable
internal fun ExactLiquidGlassPopover(
    modifier: Modifier = Modifier, trigger: @Composable (() -> Unit) -> Unit,
    content: @Composable ColumnScope.(() -> Unit) -> Unit,
) = FloatingGlass(GlassOpening.Center, modifier, trigger, content = content)
