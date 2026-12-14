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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.hypot

private val outcomes = listOf("成功", "首次失败", "慢速")
internal val actionSamples = listOf(
    glassSample("Action Button", "异步按钮", "箭头液滴合并，显示进度与结果", ShowcaseCategory.INTERACTION,
        R.drawable.chat_play, 0xff2368df, "GlassActions", outcomes, LabDraft(text = "部署到生产环境")) { draft, _ ->
        ActionPreview(draft, false)
    },
    glassSample("Slide to Confirm", "滑动确认", "滑到底确认，过半可向右快甩", ShowcaseCategory.INTERACTION,
        R.drawable.settings_arrow, 0xff00a07e, "GlassActions", outcomes, LabDraft(text = "滑动停止")) { draft, _ ->
        ActionPreview(draft, true)
    },
    glassSample("Search", "多源搜索", "搜索联系人、文件与操作，按来源筛选", ShowcaseCategory.FORM,
        R.drawable.ui_search, 0xff0795be, "GlassSearch", listOf("标准", "慢速", "文件离线")) { draft, _ ->
        val sources = remember(draft.state) {
            listOf(
                GlassSearchSource("联系人", "人", listOf(GlassSearchResult("林岚", "lin"), GlassSearchResult("陈晓", "chen")), R.drawable.ptt_members),
                GlassSearchSource("文件", "文", iconRes = R.drawable.lg_archive) { query ->
                    delay(if (draft.state == 1) 2500 else 400)
                    check(draft.state != 2)
                    rankGlassResults(listOf(GlassSearchResult("林间露营.jpg", "lin"), GlassSearchResult("周报.pdf")), query)
                },
                GlassSearchSource("操作", "设", listOf(GlassSearchResult("设置提醒"), GlassSearchResult("新建文件")), R.drawable.ptt_settings),
            )
        }
        LabStack {
            var picked by remember { mutableStateOf("") }
            ExactLiquidGlassSearch(sources, { picked = it.title }, placeholder = "搜索")
            if (picked.isEmpty()) Text("输入「林」跨来源搜索，或点图标筛选联系人、文件和操作。", Modifier.padding(horizontal = 12.dp), color = GlassSecondary, fontSize = 13.sp)
            if (picked.isNotEmpty()) SamplePanel("已选择") { Text(picked, color = GlassInk) }
        }
    },
)

@Composable
private fun ActionPreview(draft: LabDraft, slide: Boolean) {
    var reset by remember(draft) { mutableIntStateOf(0) }
    var attempts by remember(draft, reset) { mutableIntStateOf(0) }
    val run: suspend () -> Unit = {
        attempts++
        delay(if (draft.state == 2) 4000 else 1200)
        check(draft.state != 1 || attempts > 1)
    }
    if (slide) {
        val orange = Color(0xffff6900)
        var snoozed by remember { mutableStateOf(false) }
        var stopped by remember { mutableStateOf(false) }
        var clock by remember { mutableStateOf("") }
        LaunchedEffect(snoozed) {
            val format = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            while (true) {
                clock = format.format(java.util.Date(System.currentTimeMillis() + if (snoozed) 300000L else 0L))
                delay(1000)
            }
        }
        LabStack {
            Column(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (stopped) "闹钟已停止" else if (snoozed) "5 分钟后提醒" else "起床时间", color = GlassSecondary, fontSize = 18.sp)
                Text(clock, color = GlassInk, fontSize = 64.sp, lineHeight = 78.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(28.dp))
                Column(Modifier.widthIn(max = 288.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        Box(Modifier.fillMaxWidth().height((maxWidth * .34f).coerceIn(56.dp, 96.dp))
                            .clip(CircleShape).background(orange).clickable {
                                snoozed = !snoozed && !stopped
                                stopped = false
                                reset++
                            }, Alignment.Center) {
                            Text(if (stopped || snoozed) "重置" else "稍后提醒", color = Color.White,
                                fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    ExactLiquidGlassSlideToConfirm(draft.text, mirror = orange, resetKey = draft to reset,
                        pendingLabel = "正在停止", successLabel = "已停止", errorLabel = "滑动重试") {
                        run()
                        stopped = true
                    }
                }
            }
        }
        return
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val wave = remember { Animatable(1f) }
    var completed by remember(draft, reset) { mutableStateOf(false) }
    val motion = glassAnimationsEnabled()
    LaunchedEffect(completed) {
        if (completed && motion) {
            wave.snapTo(0f)
            wave.animateTo(1f, tween(980, easing = LinearOutSlowInEasing))
        } else wave.snapTo(1f)
    }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        if (wave.value < 1f) GlassOverlay {
            var topLeft by remember { mutableStateOf(Offset.Zero) }
            Canvas(Modifier.fillMaxSize().onGloballyPositioned { topLeft = it.positionInRoot() }) {
                val p = wave.value
                val at = origin - topLeft
                val radius = hypot(size.width, size.height) * p + 1f
                val blue = Color(0xff0a6cff)
                drawCircle(Brush.radialGradient(0f to Color.Transparent, .60f to Color.Transparent,
                    .82f to blue.copy(.16f), .94f to blue.copy(.48f), 1f to Color.Transparent,
                    center = at, radius = radius), radius, at, alpha = 1f-p)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            ExactLiquidGlassActionButton(draft.text, Modifier.onGloballyPositioned { origin = it.boundsInRoot().center },
                resetKey = draft to reset, pendingLabel = "正在部署", successLabel = "部署成功", errorLabel = "部署失败，重试") {
                run()
                completed = true
            }
            Text("重新开始", Modifier.clip(CircleShape).clickable { reset++ }.padding(16.dp, 10.dp),
                color = GlassSecondary, fontSize = 14.sp)
        }
    }
}
