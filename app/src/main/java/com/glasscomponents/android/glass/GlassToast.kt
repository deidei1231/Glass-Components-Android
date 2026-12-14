package com.glasscomponents.android.glass

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import kotlinx.coroutines.delay
import kotlin.math.abs

internal data class GlassNotice(
    val id: Long, val message: String, val duration: Long,
    val actionLabel: String? = null, val action: (() -> Unit)? = null,
)

internal class GlassToastState {
    private var serial = 0L
    private val stack = mutableStateListOf<GlassNotice>()
    val messages: List<GlassNotice> get() = stack
    var expanded by mutableStateOf(false)
        private set
    fun show(message: String, duration: Long = 3500, actionLabel: String? = null, action: (() -> Unit)? = null): Long {
        val id = ++serial
        stack.add(0, GlassNotice(id, message, duration, actionLabel, action))
        if (stack.size > 6) stack.removeAt(stack.lastIndex)
        expanded = false
        return id
    }
    fun update(id: Long, message: String, duration: Long = 3500) {
        val index = stack.indexOfFirst { it.id == id }
        if (index >= 0) stack[index] = GlassNotice(id, message, duration)
    }
    fun toggle() { expanded = !expanded && stack.size > 1 }
    fun dismiss(id: Long, invoke: Boolean = false) {
        val index = stack.indexOfFirst { it.id == id }
        if (index < 0) return
        val removed = stack.removeAt(index)
        if (stack.size <= 1) expanded = false
        if (invoke) removed.action?.invoke()
    }
}

@Composable
internal fun ExactLiquidGlassToast(
    state: GlassToastState, modifier: Modifier = Modifier, ripple: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    NoticeHost(state, modifier, ripple, false, content)
}

@Composable
internal fun ExactLiquidGlassMessage(
    state: GlassToastState, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit,
) = NoticeHost(state, modifier, false, true, content)

@Composable
private fun NoticeHost(
    state: GlassToastState, modifier: Modifier, ripple: Boolean, top: Boolean,
    content: @Composable BoxScope.() -> Unit,
) {
    val motion = glassAnimationsEnabled()
    val head = state.messages.firstOrNull()
    val wave = remember { Animatable(1f) }
    LaunchedEffect(head?.id, ripple) {
        if (motion && ripple && head != null) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(840, easing = LinearEasing))
        } else wave.snapTo(1f)
    }
    Box(modifier) {
        Box(Modifier.matchParentSize().graphicsLayer {
            val pull = kotlin.math.sin(wave.value * Math.PI).toFloat()
            translationY = -pull * 6.dp.toPx()
            scaleX = 1f + pull * .009f
            scaleY = scaleX
        }, content = content)
        if (head == null) return@Box
        Canvas(Modifier.matchParentSize()) {
            val p = wave.value
            if (p < 1f) drawCircle(Color(0xff72bfff).copy(.22f * (1f-p)), size.maxDimension * p,
                Offset(size.width/2, size.height - 72.dp.toPx()), style = Stroke((1-p)*28.dp.toPx()))
        }
        if (state.expanded) Box(Modifier.matchParentSize().clickable(
            remember { MutableInteractionSource() }, null, onClick = state::toggle).clearAndSetSemantics {})
        Box(Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).navigationBarsPadding().imePadding()
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .widthIn(max = 420.dp).fillMaxWidth()) {
            if (state.expanded) {
                androidx.activity.compose.BackHandler { state.toggle() }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.messages.forEach { item -> key(item.id) { ToastRow(item, state, top) } }
                }
            } else {
                val depth = (state.messages.size - 1).coerceAtMost(2)
                for (i in depth downTo 1) {
                    Box(Modifier.matchParentSize().padding(horizontal = (i*12).dp, vertical = 24.dp).offset(y = (i*7*(if (top) 1 else -1)).dp)
                        .background(GlassMuted.copy(alpha = .26f), RoundedCornerShape(28.dp)))
                }
                key(head.id) { Box(Modifier.padding(vertical = 24.dp)) { ToastRow(head, state, top) } }
            }
        }
    }
}

@Composable
private fun ToastRow(item: GlassNotice, state: GlassToastState, top: Boolean) {
    val animate = glassAnimationsEnabled()
    val enter = remember { Animatable(if (animate) 0f else 1f) }
    var drag by remember { mutableFloatStateOf(0f) }
    val dx by animateFloatAsState(drag, if (drag == 0f && animate) spring(.72f, 320f) else snap(), label = "swipe")
    val timeout = LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(
        item.duration, containsText = true, containsControls = true) ?: item.duration
    var leaving by remember { mutableStateOf<Boolean?>(null) }
    fun leave(action: Boolean = false) {
        if (leaving == null) leaving = action
    }
    LaunchedEffect(leaving) {
        if (leaving == null) {
            if (animate) enter.animateTo(1f, spring(.78f, 350f))
        } else {
            if (animate) enter.animateTo(0f, tween(190))
            state.dismiss(item.id, leaving == true)
        }
    }
    LaunchedEffect(item, state.expanded, drag != 0f) {
        if (item.duration > 0 && !state.expanded && drag == 0f) {
            delay(timeout)
            leave()
        }
    }
    ExactLiquidGlassCard(Modifier.fillMaxWidth().layout { measurable, constraints ->
        val child = measurable.measure(constraints)
        val fraction = if (leaving != null) enter.value.coerceIn(0f,1f) else 1f
        layout(child.width, (child.height*fraction).toInt()) { child.place(0, 0) }
    }.graphicsLayer {
        translationX = dx
        translationY = (enter.value-1) * (if (top) 18 else -18).dp.toPx()
        scaleX = .86f + enter.value*.14f
        scaleY = scaleX
        alpha = enter.value.coerceIn(0f,1f) * (1 - abs(dx) / size.width.coerceAtLeast(1f)).coerceIn(0f,1f)
    }.pointerInput(item.id) {
        detectHorizontalDragGestures(onDragCancel = { drag = 0f }, onDragEnd = {
            if (abs(drag) > size.width*.3f) leave() else drag = 0f
        }) { change, delta -> change.consume(); drag += delta }
    }.semantics { liveRegion = LiveRegionMode.Polite },
        compactShadow = true, tint = .89f, blur = 5.dp, cornerRadius = 28.dp, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val count = state.messages.size
            Text(item.message + if (!state.expanded && count > 1) "  ·  $count" else "",
                Modifier.weight(1f).clickable(enabled = count > 1) { state.toggle() }.padding(8.dp),
                color = GlassInk, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (item.action != null) Text(item.actionLabel ?: "操作",
                Modifier.clickable { leave(true) }.padding(8.dp), color = Color(0xff1189ff))
            Box(Modifier.size(44.dp).clickable { leave() }
                .semantics { contentDescription = "关闭通知" }, Alignment.Center) { Text("×", color = GlassSecondary, fontSize = 20.sp) }
        }
    }
}
