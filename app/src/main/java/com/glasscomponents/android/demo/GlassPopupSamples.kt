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

internal fun glassSample(
    name: String, title: String, description: String, category: ShowcaseCategory, icon: Int,
    accent: Long, source: String, states: List<String>, initial: LabDraft = LabDraft(),
    draw: @Composable (LabDraft, (String) -> Unit) -> Unit,
) = LabSample(
    id = "lg-" + name.lowercase().replace(" ", "-") + "-exact",
    title = "$name · $title", shortTitle = title, englishName = name, tagline = description,
    category = category, iconRes = icon, accentColor = Color(accent), sources = listOf("$source.kt"),
    entries = setOf("ExactLiquidGlass" + name.replace(" ", "")), states = states,
    initial = initial, editableText = initial.text.isNotBlank(), draw = draw,
)

@Composable
internal fun SamplePanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    ExactLiquidGlassCard(Modifier.fillMaxWidth(), cornerRadius = 26.dp) {
        Text(title, color = GlassSecondary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
private fun PopupPreview(draft: LabDraft, content: @Composable ColumnScope.() -> Unit) {
    val tempo = if (draft.state == 1) ExactGlassTempo.QUICK else ExactGlassTempo.DEFAULT
    CompositionLocalProvider(LocalExactGlassTempo provides tempo) { LabStack(content) }
}

private val speed = listOf("标准", "快速")
internal val popupSamples = listOf(
    glassSample("Select", "液态选择器", "从按钮拉出选项，选中后回收", ShowcaseCategory.FORM,
        R.drawable.settings_arrow, 0xff007aff, "GlassPopups", speed + "长列表") { draft, _ ->
        PopupPreview(draft) {
            val choices = listOf(GlassChoice("标准配送"), GlassChoice("加急配送"), GlassChoice("到店自取", false))
            var selected by remember { mutableStateOf<Int?>(null) }
            if (draft.state != 2) Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("配送方式", Modifier.padding(start = 12.dp), color = GlassInk, fontWeight = FontWeight.SemiBold)
                    ExactLiquidGlassSelect(choices, selected, { selected = it }, placeholder = "选择配送方式")
                }
            }
            else SamplePanel("长列表") {
                var index by remember { mutableIntStateOf(0) }
                ExactLiquidGlassSelect((1..24).map { GlassChoice("提前 $it 小时") }, index, { index = it })
            }
        }
    },
    glassSample("Dropdown Menu", "下拉操作", "单按钮与整组工具栏展开操作列表", ShowcaseCategory.INTERACTION,
        R.drawable.call_more, 0xff8359db, "GlassPopups", speed) { draft, report ->
        val items = listOf(GlassCommand("复制") { report("已复制") }, GlassCommand("归档") { report("已归档") },
            GlassCommand("移除", destructive = true) { report("已移除示例") })
        PopupPreview(draft) {
            SamplePanel("文件操作") {
                ExactLiquidGlassDropdownMenu(items) { show -> ExactLiquidGlassButton(show, label = "操作  ⌄", tint = .65f) }
            }
            SamplePanel("工具栏 · 原位展开") {
                ExactLiquidGlassDropdownMenu(items, opening = GlassOpening.Center) { show ->
                    ExactLiquidGlassButtonGroup(material = LiquidGlassMaterial.CLEAR, tint = .62f) {
                        ExactLiquidGlassButtonGroupItem({ report("已标记") }, label = "标记")
                        ExactLiquidGlassButtonGroupSeparator()
                        ExactLiquidGlassButtonGroupItem(show, iconRes = R.drawable.call_more, contentDescriptionText = "更多操作")
                    }
                }
            }
        }
    },
    glassSample("Popover", "浮动面板", "从按钮展开就地编辑面板", ShowcaseCategory.SURFACE,
        R.drawable.settings_display, 0xff169d94, "GlassPopups", speed) { draft, _ ->
        PopupPreview(draft) {
            var reminder by remember { mutableStateOf("提醒我") }
            Box(Modifier.fillMaxWidth().height(250.dp), Alignment.Center) {
                ExactLiquidGlassPopover(trigger = {
                    ExactLiquidGlassButton(it, label = reminder, tint = .75f, size = ExactGlassButtonSize.LG)
                }) { close ->
                    Text("提醒我", Modifier.padding(14.dp), color = GlassInk, fontWeight = FontWeight.SemiBold)
                    listOf("一小时后", "明天上午", "下周一").forEach { time ->
                        GlassListRow(time) { reminder = time; close() }
                    }
                }
            }
            var enabled by remember { mutableStateOf(true) }
            var level by remember { mutableFloatStateOf(.6f) }
            SamplePanel("播放设置") {
                ExactLiquidGlassPopover(trigger = { ExactLiquidGlassButton(it, label = "调节音量", tint = .7f) }) { close ->
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            Text("播放声音", color = GlassInk)
                            ExactLiquidGlassSwitch(enabled, { enabled = it })
                        }
                        ExactLiquidGlassSlider(level, { level = it }, enabled = enabled)
                        ExactLiquidGlassButton(close, label = "完成", tint = .7f)
                    }
                }
                Text(if (enabled) "音量 ${(level * 100).toInt()}%" else "静音", color = GlassSecondary)
            }
        }
    },
    glassSample("Menu", "分级菜单", "分组、单选、勾选与子菜单", ShowcaseCategory.INTERACTION,
        R.drawable.ui_menu, 0xffeb8531, "GlassPopups", listOf("下方", "左侧", "右侧")) { draft, report ->
        LabStack {
            var pinned by remember { mutableStateOf(false) }
            var order by remember { mutableStateOf("名称") }
            SamplePanel("浏览方式") {
                val commands = listOf(
                    GlassCommand("置顶", group = "显示", checked = pinned) { pinned = !pinned },
                    GlassCommand("排序方式", children = listOf("名称", "修改时间", "文件大小").map {
                        GlassCommand(it, checked = order == it) { order = it }
                    }),
                    GlassCommand("复制链接", group = "分享", shortcut = "⌘ C") { report("已复制示例链接") },
                )
                Box(Modifier.fillMaxWidth(), when (draft.state) {
                    1 -> Alignment.CenterEnd
                    2 -> Alignment.CenterStart
                    else -> Alignment.Center
                }) {
                    val mode = listOf(GlassOpening.Below, GlassOpening.Left, GlassOpening.Right)[draft.state]
                    ExactLiquidGlassMenu(commands, opening = mode) { ExactLiquidGlassButton(it, label = "更多", tint = .7f) }
                }
                Text((if (pinned) "已置顶 · " else "") + "按${order}排序", color = GlassSecondary)
            }
        }
    },
)
