package com.glasscomponents.android.demo

import com.glasscomponents.android.R
import com.glasscomponents.android.glass.*

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.activity.compose.BackHandler
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val feedbackSamples = listOf(
    glassSample("Drawer", "玻璃抽屉", "从底部升起，下滑关闭", ShowcaseCategory.SURFACE,
        R.drawable.ui_menu, 0xff5364d9, "GlassDrawer", listOf("底部", "左侧", "右侧")) { draft, _ ->
        var open by remember { mutableStateOf(false) }
        var selected by remember { mutableIntStateOf(0) }
        val folders = listOf("全部照片", "个人收藏", "最近添加", "共享相册")
        LabStack {
            SamplePanel("当前相册") {
                Text(folders[selected], color = GlassInk, fontSize = 20.sp)
                ExactLiquidGlassButton({ open = true }, label = "打开抽屉", iconRes = R.drawable.ui_menu)
            }
        }
        ExactLiquidGlassDrawer(open, { open = false }, "相册", listOf(DrawerEdge.Bottom, DrawerEdge.Left, DrawerEdge.Right)[draft.state]) {
            folders.forEachIndexed { i, label ->
                GlassListRow(label, selected = i == selected) { selected = i; open = false }
            }
        }
    },
    glassSample("Message", "顶部消息", "操作结果与连续消息", ShowcaseCategory.INTERACTION,
        R.drawable.lg_mail, 0xff2289db, "GlassToast", listOf("成功", "警告", "失败")) { draft, _ ->
        val stack = remember { GlassToastState() }
        val text = listOf("已保存更改", "存储空间不足", "同步失败，请重试")[draft.state]
        ExactLiquidGlassMessage(stack, Modifier.fillMaxSize()) {
            LabStack {
                Spacer(Modifier.height(96.dp))
                SamplePanel("消息提示") {
                    ExactLiquidGlassButton({ stack.show(text) }, label = "显示消息", tint = .65f)
                    ExactLiquidGlassButton({
                        listOf("文档已更新", "照片已同步", "设置已保存").forEach { stack.show(it, 6000) }
                    }, label = "连续消息", tint = .65f)
                }
            }
        }
    },
    glassSample("Toast", "堆叠通知", "展开消息、滑动关闭、撤销与进度更新", ShowcaseCategory.INTERACTION,
        R.drawable.lg_mail, 0xff0b9f87, "GlassToast", listOf("涟漪", "轻量")) { draft, _ ->
        val stack = remember { GlassToastState() }
        val scope = rememberCoroutineScope()
        var archived by remember { mutableIntStateOf(0) }
        ExactLiquidGlassToast(stack, Modifier.fillMaxSize(), ripple = draft.state == 0) {
            LabStack {
                SamplePanel("已归档 $archived 条消息") {
                    ExactLiquidGlassButton({
                        archived++
                        stack.show("已归档 1 条消息", 6000, "撤销") { archived-- }
                    }, label = "归档消息", tint = .66f)
                    ExactLiquidGlassButton({
                        listOf("已同步照片", "已同步视频", "已同步文档").forEach { stack.show(it, 6000) }
                    }, label = "连续通知", tint = .66f)
                    ExactLiquidGlassButton({
                        val id = stack.show("正在上传…", duration = 0)
                        scope.launch { delay(1600); stack.update(id, "上传完成") }
                    }, label = "模拟上传", tint = .66f)
                }
            }
        }
    },
    glassSample("Sweep", "波纹转场", "由边缘或中心向外折射，切换整页", ShowcaseCategory.SURFACE,
        R.drawable.v12_theme_sun, 0xff6e5ae0, "GlassSweep", listOf("底部", "左侧", "中心")) { draft, _ ->
        var scene by remember { mutableStateOf<Boolean?>(null) }
        val mode = SweepFrom.entries[draft.state]
        LabStack {
            SamplePanel("全屏预览 · ${listOf("底部", "左侧", "中心")[draft.state]}") {
                ExactLiquidGlassButton({ scene = false }, label = "按钮触发", tint = .65f)
                ExactLiquidGlassButton({ scene = true }, label = "滑动触发", tint = .65f)
            }
        }
        scene?.let { slide ->
            GlassOverlay { SweepPreview(mode, slide) { scene = null } }
        }
    },
)

@Composable
internal fun SweepPreview(mode: SweepFrom, slide: Boolean, close: () -> Unit) {
    BackHandler { close() }
    var done by remember { mutableStateOf(false) }
    var lean by remember { mutableFloatStateOf(0f) }
    ExactLiquidGlassSweep(done, Modifier.fillMaxSize(), mode, Offset(.5f, .56f), { lean }) { night ->
        val sky = if (night) listOf(Color(0xff121a47), Color(0xff40368b), Color(0xff1579af))
        else listOf(Color(0xff2387d9), Color(0xff97dcf7), Color(0xffffd19a))
        Box(Modifier.fillMaxSize().clickable(
            remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}) {
            // Rasterize the static sky once per scene and viewport, including on software GPUs.
            Box(Modifier.matchParentSize().drawWithCache {
                val bitmap = ImageBitmap(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bitmap), size) {
                    drawRect(Brush.verticalGradient(sky))
                    val sun = Offset(size.width*.66f, size.height*.28f)
                    drawCircle(Brush.radialGradient(listOf(Color.White.copy(.5f), Color.Transparent), sun, size.width*.42f),
                        size.width*.42f, sun)
                    drawCircle(if (night) Color.White else Color(0xfffff1b7), size.width*.125f, sun)
                    if (night) {
                        drawCircle(Color(0xff383575), size.width*.108f, sun - Offset(size.width*.05f, size.width*.04f))
                        for (i in 1..48) drawCircle(Color.White.copy(.68f), 1.dp.toPx(),
                            Offset(size.width * ((i * 73) % 97) / 97f, size.height * ((i * 47) % 79) / 146f))
                    }
                    for (i in 0..4) {
                        drawCircle(Color(0xff082d62).copy(.16f + i*.065f), size.width*(.84f+i*.05f),
                            Offset(size.width * (if (i % 2 == 0) .08f else .94f), size.height*(.94f+i*.075f)))
                    }
                }
                onDrawBehind { drawImage(bitmap) }
            })
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
                SkyAction("退出", close)
                Column(Modifier.align(Alignment.Center).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    Text(if (night) "月夜" else "晴日", color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                    if (night) SkyAction("回到白天") { done = false }
                    else if (slide) ExactLiquidGlassSlideToConfirm("滑动入夜", onPull = { lean = it }) {
                        delay(180)
                        done = true
                    } else ExactLiquidGlassActionButton("切换夜色", successLabel = "夜色降临") {
                        delay(650)
                        done = true
                    }
                }
            }
        }
    }
}

@Composable
private fun SkyAction(label: String, click: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(label, Modifier.clip(shape).background(Color.White.copy(.22f)).border(1.dp, Color.White.copy(.52f), shape)
        .clickable(onClick = click).padding(horizontal = 20.dp, vertical = 12.dp), color = Color.White,
        fontWeight = FontWeight.Medium)
}
