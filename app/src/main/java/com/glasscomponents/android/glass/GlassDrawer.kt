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
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.onSizeChanged

internal enum class DrawerEdge { Left, Right, Bottom }

internal fun shouldCloseDrawer(offset: Float, velocity: Float, length: Float): Boolean =
    velocity > 1000f || (velocity >= -1000f && offset > length * .32f)

@Composable
internal fun ExactLiquidGlassDrawer(
    open: Boolean, onDismiss: () -> Unit, title: String, edge: DrawerEdge = DrawerEdge.Bottom,
    content: @Composable ColumnScope.() -> Unit,
) {
    val animate = glassAnimationsEnabled()
    val progress = remember { Animatable(0f) }
    var length by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val displacement by animateFloatAsState(offset, if (dragging || !animate) snap() else spring(.85f, 400f), label = "drawer")
    LaunchedEffect(open) {
        if (open) offset = 0f
        progress.animateTo(if (open) 1f else 0f, if (animate) tween(if (open) 300 else 205) else snap())
    }
    if (!open && progress.value == 0f) return
    GlassOverlay {
        BackHandler { if (open) onDismiss() }
        val bottom = edge == DrawerEdge.Bottom
        val sign = if (edge == DrawerEdge.Left) -1f else 1f
        val alignment = when (edge) {
            DrawerEdge.Left -> Alignment.CenterStart
            DrawerEdge.Right -> Alignment.CenterEnd
            DrawerEdge.Bottom -> Alignment.BottomCenter
        }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().graphicsLayer {
                alpha = progress.value * (1f - displacement/length).coerceIn(0f,1f)
            }.background(Color.Black.copy(.32f)).clickable(remember { MutableInteractionSource() }, null) {
                if (open) onDismiss()
            }.clearAndSetSemantics { })
            val bounds = if (bottom) Modifier.fillMaxWidth().heightIn(max = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * .85f)
                else Modifier.widthIn(max = 400.dp).fillMaxWidth(.84f).fillMaxHeight()
            ExactLiquidGlassCard(Modifier.align(alignment).safeDrawingPadding().padding(8.dp).then(bounds)
                .onSizeChanged { length = (if (bottom) it.height else it.width).toFloat().coerceAtLeast(1f) }
                .graphicsLayer {
                    val distance = (length + 32.dp.toPx()) * (1f-progress.value) + displacement
                    if (bottom) translationY = distance else translationX = sign * distance
                }.semantics { paneTitle = title }
                .clickable(remember { MutableInteractionSource() }, null) {}
                .draggable(rememberDraggableState { delta ->
                    offset = (offset + delta * sign).coerceIn(0f, length)
                }, if (bottom) Orientation.Vertical else Orientation.Horizontal, enabled = open,
                    onDragStarted = { dragging = true },
                    onDragStopped = { speed ->
                        dragging = false
                        if (shouldCloseDrawer(offset, sign * speed, length)) onDismiss() else offset = 0f
                    }),
                compactShadow = true, tint = .9f, blur = 7.dp, cornerRadius = 30.dp) {
                if (bottom) Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp,4.dp)
                    .background(GlassMuted.copy(.55f), RoundedCornerShape(2.dp)))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), color = GlassInk, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    ExactLiquidGlassButton(onDismiss, iconRes = com.glasscomponents.android.R.drawable.ui_close,
                        contentDescriptionText = "关闭抽屉", size = ExactGlassButtonSize.SM)
                }
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 12.dp), content = content)
            }
        }
    }
}
