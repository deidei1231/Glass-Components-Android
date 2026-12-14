package com.glasscomponents.android.demo

import com.glasscomponents.android.glass.*

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscomponents.android.R
import kotlin.math.hypot
import kotlin.math.roundToInt

internal val labLiquidGlassSamples = listOf(
    LabSample(
        id = "lg-button-exact",
        title = "GlassButton · 1:1 液态玻璃按钮",
        shortTitle = "液态按钮",
        englishName = "GlassButton",
        tagline = "点击、长按与拖动反馈",
        category = ShowcaseCategory.INTERACTION,
        iconRes = R.drawable.chat_play,
        accentColor = Color(0xff007aff),
        sources = listOf("LiquidGlassButtonExact.kt"),
        entries = setOf("ExactLiquidGlassButton"),
        states = listOf("标准交互", "全部禁用态"),
        initial = LabDraft(text = "Play", amount = 0f),
        editableText = true,
        adjustable = true,
        draw = { draft, report -> LabExactGlassButton(draft, report) },
    ),
    LabSample(
        id = "lg-button-group-exact",
        title = "GlassButtonGroup · 1:1 液态玻璃按钮组",
        shortTitle = "按钮组与菜单",
        englishName = "ButtonGroup",
        tagline = "组合按钮，展开更多操作",
        category = ShowcaseCategory.INTERACTION,
        iconRes = R.drawable.call_more,
        accentColor = Color(0xff5e5ce6),
        sources = listOf("LiquidGlassButtonGroupExact.kt"),
        entries = setOf(
            "ExactLiquidGlassButtonGroup",
            "ExactLiquidGlassButtonGroupItem",
            "ExactLiquidGlassButtonGroupSeparator",
            "ExactLiquidGlassButtonGroupText",
            "ExactLiquidGlassMenuButtonGroup",
        ),
        states = listOf("标准交互", "全部禁用态"),
        initial = LabDraft(amount = 0f),
        adjustable = true,
        draw = { draft, report -> LabExactGlassButtonGroup(draft, report) },
    ),
    LabSample(
        id = "lg-input-exact",
        title = "GlassInput · 1:1 液态玻璃输入框",
        shortTitle = "液滴输入框",
        englishName = "GlassInput",
        tagline = "输入、清除与错误提示",
        category = ShowcaseCategory.INTERACTION,
        iconRes = R.drawable.lg_mail,
        accentColor = Color(0xff0ea5e9),
        sources = listOf("LiquidGlassInputExact.kt"),
        entries = setOf(
            "ExactLiquidGlassInput",
            "ExactLiquidGlassField",
            "ExactLiquidGlassInputErrorHost",
        ),
        states = listOf("标准交互", "全部禁用态"),
        initial = LabDraft(text = "you@example.com", amount = 0.74f),
        editableText = true,
        adjustable = true,
        draw = { draft, report -> LabExactGlassInput(draft, report) },
    ),
    LabSample(
        id = "lg-tabs-exact",
        title = "GlassTabs · 1:1 游走玻璃透镜分页",
        shortTitle = "游走分页",
        englishName = "GlassTabs",
        tagline = "点击或滑动切换选项",
        category = ShowcaseCategory.SURFACE,
        iconRes = R.drawable.settings_display,
        accentColor = Color(0xff8b5cf6),
        sources = listOf("LiquidGlassExactKit.kt"),
        entries = setOf("ExactLiquidGlassTabs"),
        states = listOf("标准交互", "禁用态"),
        initial = LabDraft(text = "Week"),
        draw = { draft, report -> LabExactGlassTabs(draft, report) },
    ),
    LabSample(
        id = "lg-card-exact",
        title = "GlassCard · 1:1 磨砂折射玻璃卡片",
        shortTitle = "折射卡片",
        englishName = "GlassCard",
        tagline = "为内容添加玻璃背景",
        category = ShowcaseCategory.SURFACE,
        iconRes = R.drawable.lg_archive,
        accentColor = Color(0xffec4899),
        sources = listOf("LiquidGlassExactKit.kt"),
        entries = setOf("ExactLiquidGlassCard"),
        states = listOf("标准折射", "纯水晶", "重磨砂"),
        initial = LabDraft(text = "Liquid Glass Card", amount = 0.20f),
        editableText = true,
        adjustable = true,
        draw = { draft, report -> LabExactGlassCard(draft, report) },
    ),
    LabSample(
        id = "lg-slider-exact",
        title = "RangeSlider · 1:1 液态玻璃滑块",
        shortTitle = "透镜滑块",
        englishName = "RangeSlider",
        tagline = "拖动滑块调节数值",
        category = ShowcaseCategory.FORM,
        iconRes = R.drawable.settings_arrow,
        accentColor = Color(0xff10b981),
        sources = listOf("LiquidGlassExactKit.kt"),
        entries = setOf("ExactLiquidGlassSlider"),
        states = listOf("标准交互", "禁用态"),
        initial = LabDraft(amount = 0.56f),
        adjustable = true,
        draw = { draft, report -> LabExactGlassSlider(draft, report) },
    ),
    LabSample(
        id = "lg-switch-exact",
        title = "Switch · 1:1 液态玻璃开关",
        shortTitle = "液态开关",
        englishName = "GlassSwitch",
        tagline = "点击或轻扫切换状态",
        category = ShowcaseCategory.FORM,
        iconRes = R.drawable.channel_selected,
        accentColor = Color(0xff171717),
        sources = listOf("LiquidGlassExactKit.kt"),
        entries = setOf("ExactLiquidGlassSwitch"),
        states = listOf("标准交互", "禁用态"),
        initial = LabDraft(),
        draw = { draft, report -> LabExactGlassSwitch(draft, report) },
    ),
    LabSample(
        id = "lg-datereel-exact",
        title = "DateReel · 1:1 3D 惯性日期滚轮",
        shortTitle = "3D 日期滚轮",
        englishName = "DateReel",
        tagline = "滚动选择日期和时间",
        category = ShowcaseCategory.FORM,
        iconRes = R.drawable.record_clock,
        accentColor = Color(0xfff59e0b),
        sources = listOf("LiquidGlassExactKit.kt"),
        entries = setOf("ExactLiquidGlassDateReel"),
        states = listOf("日期+时间", "仅日期", "仅时间", "禁用态"),
        initial = LabDraft(),
        draw = { draft, report -> LabExactGlassDateReel(draft, report) },
    ),
) + popupSamples + actionSamples + controlSamples + feedbackSamples

@Composable
private fun LabSectionCaption(title: String, hint: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = GlassInk, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Text(hint, color = GlassMuted, fontSize = 11.5.sp)
    }
}

/**
 * 1:1 recreation of https://liquidglass.onemorethink.dev/docs/button
 * Hero demo (fine 40dp radial-faded grid + XL tint=0 Play button) + tint/size/tinted comparison stages.
 */
@Composable
private fun LabExactGlassButton(draft: LabDraft, report: (String) -> Unit) {
    val dark = glassIsDark
    val enabled = draft.state == 0
    val heroTint = draft.amount.coerceIn(0f, 1f)
    val heroLabel = draft.text.takeIf { it.isNotBlank() }

    LabStack {
        LabSectionCaption(
            "Hero · GlassButton (size=xl, tint=${(heroTint * 100).roundToInt()}%)",
            "1:1 复刻官网主示例：40dp 径向渐隐网格 + 纯透液态玻璃折射、内阴影、高光与凝胶拖拽",
        )
        // Exact Hero Stage from button.md: 13x7 fine 40dp radial-faded grid directly behind the XL clear GlassButton
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
                .clip(RoundedCornerShape(20.dp)),
            background = {
                val base = GlassCanvas
                val lineColor = if (dark) Color.White else Color.Black
                Canvas(Modifier.fillMaxSize().background(base)) {
                    val cell = 40.dp.toPx()
                    val cols = 13
                    val rows = 7
                    val gridW = cols * cell
                    val gridH = rows * cell
                    val ox = (size.width - gridW) * 0.5f
                    val oy = (size.height - gridH) * 0.5f
                    val stroke = 1.dp.toPx()
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            val dist = hypot((c - (cols - 1) / 2f) / (cols / 2f), (r - (rows - 1) / 2f) / (rows / 2f))
                            val fade = ((1f - dist) / 0.45f).coerceIn(0f, 1f)
                            if (fade <= 0.01f) continue
                            val col = lineColor.copy(alpha = 0.14f * fade)
                            val x = ox + c * cell
                            val y = oy + r * cell
                            drawLine(col, Offset(x, y), Offset(x + cell, y), strokeWidth = stroke)
                            drawLine(col, Offset(x, y), Offset(x, y + cell), strokeWidth = stroke)
                        }
                    }
                }
            },
            overlays = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ExactLiquidGlassButton(
                        onClick = { report("点击 Hero GlassButton") },
                        material = LiquidGlassMaterial.CLEAR,
                        size = ExactGlassButtonSize.XL,
                        tint = heroTint,
                        iconRes = R.drawable.chat_play,
                        iconAtEnd = false,
                        enabled = enabled,
                        label = heroLabel,
                    )
                }
            },
        )

        Spacer(Modifier.height(6.dp))
        LabSectionCaption("Clear · 不同透明度 (tint = 0 / 0.3 / 0.6)", "放在彩带与网格上对比边缘折射弯曲与色散")
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(20.dp)),
            background = {
                val base = GlassCanvas
                Canvas(Modifier.fillMaxSize().background(base)) {
                    val bands = listOf(Color(0xff38bdf8), Color(0xff818cf8), Color(0xfff472b6), Color(0xfffbbf24), Color(0xff34d399))
                    val bw = size.width / bands.size
                    bands.forEachIndexed { idx, color ->
                        drawRect(
                            Brush.verticalGradient(
                                listOf(color.copy(alpha = if (dark) 0.55f else 0.42f), color.copy(alpha = if (dark) 0.25f else 0.18f)),
                            ),
                            topLeft = Offset(idx * bw, 0f),
                            size = Size(bw + 1f, size.height),
                        )
                    }
                    val step = 28.dp.toPx()
                    val grid = if (dark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.14f)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        y += step
                    }
                }
            },
            overlays = {
                Column(
                    Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExactLiquidGlassButton(
                            onClick = { report("tint = 0") },
                            tint = 0f,
                            size = ExactGlassButtonSize.MD,
                            enabled = enabled,
                            label = "0%",
                        )
                        ExactLiquidGlassButton(
                            onClick = { report("tint = 0.3") },
                            tint = 0.3f,
                            size = ExactGlassButtonSize.MD,
                            enabled = enabled,
                            label = "30%",
                        )
                        ExactLiquidGlassButton(
                            onClick = { report("tint = 0.6") },
                            tint = 0.6f,
                            size = ExactGlassButtonSize.MD,
                            enabled = enabled,
                            label = "60%",
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExactLiquidGlassButton(
                            onClick = { report("sm 32dp") },
                            tint = 0f,
                            size = ExactGlassButtonSize.SM,
                            enabled = enabled,
                            label = "SM",
                        )
                        ExactLiquidGlassButton(
                            onClick = { report("md 40dp") },
                            tint = 0f,
                            size = ExactGlassButtonSize.MD,
                            enabled = enabled,
                            label = "MD",
                        )
                        ExactLiquidGlassButton(
                            onClick = { report("lg 48dp") },
                            tint = 0f,
                            size = ExactGlassButtonSize.LG,
                            iconRes = R.drawable.settings_arrow,
                            iconAtEnd = true,
                            enabled = enabled,
                            label = "LG",
                        )
                    }
                }
            },
        )

        Spacer(Modifier.height(6.dp))
        LabSectionCaption("Tinted · 着色液态玻璃", "保留与官网一致的内部暗角、顶面冷光吸收、右侧高光、底部焦散与按压内发光")
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExactLiquidGlassButton(
                onClick = { report("Save") },
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xff0ea5e9),
                size = ExactGlassButtonSize.MD,
                enabled = enabled,
                label = "Save",
            )
            ExactLiquidGlassButton(
                onClick = { report("Continue") },
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xff171717),
                size = ExactGlassButtonSize.MD,
                iconRes = R.drawable.settings_arrow,
                iconAtEnd = true,
                enabled = enabled,
                label = "Continue",
            )
            ExactLiquidGlassButton(
                onClick = { report("Icon") },
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xff059669),
                size = ExactGlassButtonSize.MD,
                iconRes = R.drawable.chat_plus,
                contentDescriptionText = "新增",
                enabled = enabled,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExactLiquidGlassButton(
                onClick = { report("接听") },
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xff16a34a),
                size = ExactGlassButtonSize.LG,
                iconRes = R.drawable.call_start,
                enabled = enabled,
                label = "接听",
            )
            ExactLiquidGlassButton(
                onClick = { report("挂断") },
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xffe11d48),
                size = ExactGlassButtonSize.LG,
                iconRes = R.drawable.call_end,
                enabled = enabled,
                label = "挂断",
            )
        }

        Spacer(Modifier.height(6.dp))
        LabSectionCaption("Icon-Only · 纯图标默认真圆 (SM / MD / LG / XL)", "与文字按钮共用同一套 Clear 0% 实时光学折射透镜，彩带网格上可见边缘弯曲与色散")
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(20.dp)),
            background = {
                val base = GlassCanvas
                Canvas(Modifier.fillMaxSize().background(base)) {
                    val bands = listOf(Color(0xff38bdf8), Color(0xff818cf8), Color(0xfff472b6), Color(0xfffbbf24), Color(0xff34d399))
                    val bw = size.width / bands.size
                    bands.forEachIndexed { idx, color ->
                        drawRect(
                            Brush.verticalGradient(
                                listOf(color.copy(alpha = if (dark) 0.55f else 0.42f), color.copy(alpha = if (dark) 0.25f else 0.18f)),
                            ),
                            topLeft = Offset(idx * bw, 0f),
                            size = Size(bw + 1f, size.height),
                        )
                    }
                    val step = 28.dp.toPx()
                    val grid = if (dark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.14f)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        y += step
                    }
                }
            },
            overlays = {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExactLiquidGlassButton(
                        onClick = { report("圆形 SM") },
                        material = LiquidGlassMaterial.CLEAR,
                        tint = 0f,
                        size = ExactGlassButtonSize.SM,
                        iconRes = R.drawable.chat_play,
                        contentDescriptionText = "播放 SM",
                        enabled = enabled,
                    )
                    ExactLiquidGlassButton(
                        onClick = { report("圆形 MD") },
                        material = LiquidGlassMaterial.CLEAR,
                        tint = 0f,
                        size = ExactGlassButtonSize.MD,
                        iconRes = R.drawable.ui_close,
                        contentDescriptionText = "关闭 MD",
                        enabled = enabled,
                    )
                    ExactLiquidGlassButton(
                        onClick = { report("圆形 LG") },
                        material = LiquidGlassMaterial.CLEAR,
                        tint = 0f,
                        size = ExactGlassButtonSize.LG,
                        iconRes = R.drawable.chat_plus,
                        contentDescriptionText = "新增 LG",
                        enabled = enabled,
                    )
                    ExactLiquidGlassButton(
                        onClick = { report("圆形 XL") },
                        material = LiquidGlassMaterial.CLEAR,
                        tint = 0f,
                        size = ExactGlassButtonSize.XL,
                        iconRes = R.drawable.channel_selected,
                        contentDescriptionText = "确认 XL",
                        enabled = enabled,
                    )
                }
            },
        )

        Spacer(Modifier.height(6.dp))
        LabSectionCaption(
            "Disabled · iOS 26 液态玻璃禁用态",
            "冷灰液态玻璃 + 灰化图标/文案，按压膨胀、内发光与凝胶拖拽与正常态完全一致，仅不触发回调",
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ExactLiquidGlassButton(
                    onClick = { report("点击正常 × 按钮") },
                    material = LiquidGlassMaterial.CLEAR,
                    tint = 0.72f,
                    size = ExactGlassButtonSize.LG,
                    iconRes = R.drawable.ui_close,
                    contentDescriptionText = "关闭（正常态）",
                    enabled = true,
                )
                Text("正常态 ×", color = GlassMuted, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("禁用态 ✓（可按压无回调）", color = GlassMuted, fontSize = 12.sp)
                ExactLiquidGlassButton(
                    onClick = { report("不应触发") },
                    material = LiquidGlassMaterial.CLEAR,
                    tint = 0.72f,
                    size = ExactGlassButtonSize.LG,
                    iconRes = R.drawable.channel_selected,
                    contentDescriptionText = "确认（禁用态）",
                    enabled = false,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExactLiquidGlassButton(
                onClick = { report("不应触发") },
                material = LiquidGlassMaterial.CLEAR,
                tint = 0f,
                size = ExactGlassButtonSize.MD,
                iconRes = R.drawable.chat_play,
                enabled = false,
                label = "Clear 禁用",
            )
            ExactLiquidGlassButton(
                onClick = { report("不应触发") },
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xff0ea5e9),
                size = ExactGlassButtonSize.MD,
                enabled = false,
                label = "Tinted 禁用",
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ExactLiquidGlassButton(
                onClick = { report("不应触发") },
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xff171717),
                size = ExactGlassButtonSize.MD,
                iconRes = R.drawable.chat_plus,
                contentDescriptionText = "禁用圆形按钮",
                enabled = false,
            )
            Text("纯图标禁用按钮保持 1:1 真圆", color = GlassMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun LabExactGlassTabs(draft: LabDraft, report: (String) -> Unit) {
    val enabled = draft.state == 0
    var rangeTab by remember { mutableIntStateOf(1) }
    var iconTab by remember { mutableIntStateOf(0) }
    var smTab by remember { mutableIntStateOf(0) }
    var lgTab by remember { mutableIntStateOf(1) }

    LabStack {
        LabSectionCaption(
            "Travel · 游走玻璃透镜分页 (MD)",
            "点击切换，或按住滑块左右拖动：静止为纯平高亮胶囊，移动时胀大为透明折射玻璃透镜弯曲下方文字",
        )
        ExactLiquidGlassTabs(
            options = listOf(
                ExactGlassTabOption("Day"),
                ExactGlassTabOption("Week"),
                ExactGlassTabOption("Month"),
            ),
            selectedIndex = rangeTab,
            onSelect = { rangeTab = it; report("切换分页：${listOf("Day", "Week", "Month")[it]}") },
            size = ExactGlassTabsSize.MD,
            enabled = enabled,
        )

        Spacer(Modifier.height(10.dp))
        LabSectionCaption("带图标分页 · 频道 / 成员 / 工作台", "按住横向滑过文字与图标观察实时放大与边缘折射")
        ExactLiquidGlassTabs(
            options = listOf(
                ExactGlassTabOption("对讲", R.drawable.ptt_nav),
                ExactGlassTabOption("通讯录", R.drawable.ptt_members),
                ExactGlassTabOption("工作台", R.drawable.ptt_settings),
            ),
            selectedIndex = iconTab,
            onSelect = { iconTab = it; report("切换业务页 #${it + 1}") },
            size = ExactGlassTabsSize.LG,
            enabled = enabled,
        )

        Spacer(Modifier.height(10.dp))
        LabSectionCaption("尺寸对比 · SM (28dp) & LG (40dp)", "统一按高度档位控制密度")
        ExactLiquidGlassTabs(
            options = listOf(
                ExactGlassTabOption("全部"),
                ExactGlassTabOption("在线"),
                ExactGlassTabOption("讲话中"),
                ExactGlassTabOption("已锁"),
            ),
            selectedIndex = smTab,
            onSelect = { smTab = it },
            size = ExactGlassTabsSize.SM,
            enabled = enabled,
        )
        Spacer(Modifier.height(8.dp))
        ExactLiquidGlassTabs(
            options = listOf(
                ExactGlassTabOption("半双工"),
                ExactGlassTabOption("全双工"),
            ),
            selectedIndex = lgTab,
            onSelect = { lgTab = it },
            size = ExactGlassTabsSize.LG,
            enabled = enabled,
        )
    }
}

@Composable
private fun LabExactGlassCard(draft: LabDraft, report: (String) -> Unit) {
    val dark = glassIsDark
    val animate = glassAnimationsEnabled()
    val blurDp = when (draft.state) {
        1 -> 0.dp
        2 -> 12.dp
        else -> 2.5.dp
    }
    val customTint = if (draft.state == 1) 0.14f else draft.amount.coerceIn(0f, 1f)
    val title = draft.text.ifBlank { "Liquid Glass Card" }
    val marqueePhase by if (animate) {
        rememberInfiniteTransition(label = "card-marquee").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "marquee-phase",
        )
    } else {
        remember { mutableFloatStateOf(0.25f) }
    }

    LabStack {
        LabSectionCaption(
            "Hold · 液态玻璃折射卡片 (blur=${blurDp.value.roundToInt()}dp, tint=${(customTint * 100).roundToInt()}%)",
            "复刻官网彩块走马灯背景：透视清晰、四边 1/4 圆厚玻璃倒角折射与色散，拖上方滑条调透明度",
        )
        // Exact sliding vivid pill marquee backdrop from https://liquidglass.onemorethink.dev/docs/card
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(276.dp)
                .clip(RoundedCornerShape(24.dp)),
            background = {
                Canvas(Modifier.fillMaxSize().background(if (dark) Color(0xff0a0c12) else Color(0xfff4f5f7))) {
                    val w = size.width
                    val h = size.height
                    val palette = listOf(
                        Color(0xff0a84ff),
                        Color(0xffff6b3d),
                        Color(0xff30d158),
                        Color(0xffff375f),
                        Color(0xffffd60a),
                        Color(0xffbf5af2),
                    )
                    val grid = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
                    val step = 28.dp.toPx()
                    var gx = 0f
                    while (gx < w) {
                        drawLine(grid, Offset(gx, 0f), Offset(gx, h), 1.dp.toPx())
                        gx += step
                    }
                    var gy = 0f
                    while (gy < h) {
                        drawLine(grid, Offset(0f, gy), Offset(w, gy), 1.dp.toPx())
                        gy += step
                    }
                    // Five dense counter-scrolling marquee rows spanning 100% height so top, center, bottom & all 4 edges refract vividly!
                    val pillW = 72.dp.toPx()
                    val pillH = 44.dp.toPx()
                    val gapX = 12.dp.toPx()
                    val stride = pillW + gapX
                    val cycleW = stride * palette.size
                    val rowGapY = 10.dp.toPx()
                    val rowStep = pillH + rowGapY
                    val startY = (h - (rowStep * 5f - rowGapY)) * 0.5f
                    for (rowIdx in 0 until 5) {
                        val topY = startY + rowIdx * rowStep
                        val dir = if (rowIdx % 2 == 0) -1f else 1f
                        val shift = ((marqueePhase * cycleW * dir) % cycleW + cycleW) % cycleW
                        var repeat = -1
                        while (repeat <= 2) {
                            palette.forEachIndexed { idx, color ->
                                val x = repeat * cycleW + idx * stride - shift + rowIdx * 26.dp.toPx()
                                if (x + pillW >= -20f && x <= w + 20f) {
                                    val c = color.copy(alpha = if (dark) 0.90f else 0.95f)
                                    drawRoundRect(
                                        color = c,
                                        topLeft = Offset(x, topY),
                                        size = Size(pillW, pillH),
                                        cornerRadius = CornerRadius(pillH * 0.5f, pillH * 0.5f),
                                    )
                                }
                            }
                            repeat++
                        }
                    }
                }
            },
            overlays = {
                Box(Modifier.fillMaxSize().padding(22.dp), contentAlignment = Alignment.Center) {
                    ExactLiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        blur = blurDp,
                        tint = customTint,
                        liveTick = { marqueePhase },
                    ) {
                        Text(title, color = GlassInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "背面流动彩色胶囊穿过卡片时，中心呈通透柔磨砂，四周边框把色块拉弯并折射出棱镜高光。",
                            color = GlassInk.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        ExactLiquidGlassButton(
                            onClick = { report("点击卡片内操作") },
                            material = LiquidGlassMaterial.TINTED,
                            tintedColor = Color(0xff0ea5e9),
                            size = ExactGlassButtonSize.SM,
                            label = "查看详情",
                        )
                    }
                }
            },
        )

        Spacer(Modifier.height(6.dp))
        LabSectionCaption("Clearer & Tinted · 纯透明折射 vs 着色玻璃对比", "左侧 blur=0dp tint=0.14 纯水晶折射，右侧着色液态玻璃")
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(22.dp)),
            background = {
                Canvas(Modifier.fillMaxSize().background(if (dark) Color(0xff0a0c12) else Color(0xfff4f5f7))) {
                    val bands = listOf(Color(0xff0a84ff), Color(0xffff6b3d), Color(0xff30d158), Color(0xffff375f), Color(0xffffd60a), Color(0xffbf5af2))
                    val bw = size.width / bands.size
                    bands.forEachIndexed { idx, col ->
                        drawRect(
                            color = col.copy(alpha = if (dark) 0.72f else 0.78f),
                            topLeft = Offset(idx * bw, 0f),
                            size = Size(bw + 1f, size.height),
                        )
                    }
                }
            },
            overlays = {
                Row(
                    Modifier.fillMaxSize().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ExactLiquidGlassCard(
                        modifier = Modifier.weight(1f),
                        blur = 0.dp,
                        tint = 0.14f,
                        cornerRadius = 24.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Text("Clearer", color = GlassInk, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text("blur=0 · tint=0.14", color = GlassInk.copy(alpha = 0.76f), fontSize = 11.5.sp)
                    }
                    ExactLiquidGlassCard(
                        modifier = Modifier.weight(1f),
                        material = LiquidGlassMaterial.TINTED,
                        tintedColor = Color(0xff0ea5e9),
                        cornerRadius = 24.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Text("Tinted", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text("Sky 500 着色", color = Color.White.copy(alpha = 0.88f), fontSize = 11.5.sp)
                    }
                }
            },
        )
    }
}

@Composable
private fun LabExactGlassSlider(draft: LabDraft, report: (String) -> Unit) {
    val enabled = draft.state == 0
    var mainVal by remember(draft.amount) { mutableFloatStateOf(draft.amount) }
    var micGain by remember { mutableFloatStateOf(0.74f) }
    var squelch by remember { mutableFloatStateOf(0.32f) }

    LabStack {
        LabSectionCaption(
            "Slide · 液态玻璃滑块 (${(mainVal * 100).roundToInt()}%)",
            "静止为 34×22dp 白色磨砂胶囊；按住拖动时弹性张开为 60×36dp 透明折射大透镜，蓝轨与色散清晰可见",
        )
        ExactLiquidGlassSlider(
            value = mainVal,
            onValueChange = { mainVal = it },
            accent = Color(0xff3291ff),
            enabled = enabled,
        )

        Spacer(Modifier.height(10.dp))
        LabSectionCaption("翡翠绿 · 麦克风增益 (${(micGain * 100).roundToInt()}%)", "按住滑块感受弹簧过冲与玻璃折射")
        ExactLiquidGlassSlider(
            value = micGain,
            onValueChange = { micGain = it },
            accent = Color(0xff16a34a),
            enabled = enabled,
        )

        Spacer(Modifier.height(10.dp))
        LabSectionCaption("琥珀红 · 静噪阈值 (${(squelch * 100).roundToInt()}%)", "支持点击轨道直达或连续拖拽")
        ExactLiquidGlassSlider(
            value = squelch,
            onValueChange = { squelch = it },
            accent = Color(0xffe11d48),
            enabled = enabled,
        )

        Spacer(Modifier.height(10.dp))
        LabSectionCaption("Disabled · 禁用滑块", "静默哑光石英态，不响应拖拽")
        ExactLiquidGlassSlider(
            value = 0.45f,
            onValueChange = {},
            enabled = false,
        )
    }
}

@Composable
private fun LabExactGlassSwitch(draft: LabDraft, report: (String) -> Unit) {
    val enabled = draft.state == 0
    var s1 by remember { mutableStateOf(true) }
    var s2 by remember { mutableStateOf(false) }
    var sBlack by remember { mutableStateOf(true) }
    var s3 by remember { mutableStateOf(true) }
    var s4 by remember { mutableStateOf(true) }

    LabStack {
        LabSectionCaption(
            "Flip · 液态玻璃开关 (SM / MD / LG)",
            "静止为纯白磨砂胶囊；点击、拖动或轻甩跨轨瞬间胀大 1.55x 为全透明折射透镜，落位后平滑回磨砂",
        )
        ExactLiquidGlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(16.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("默认尺寸 (MD · 28dp)", color = GlassInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("点按或横向拖动 / 轻甩切换", color = GlassMuted, fontSize = 11.5.sp)
                }
                ExactLiquidGlassSwitch(
                    checked = s1,
                    onCheckedChange = { s1 = it; report(if (it) "已开启 MD" else "已关闭 MD") },
                    size = ExactGlassSwitchSize.MD,
                    enabled = enabled,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("大号展示 (LG · 36dp)", color = GlassInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("最容易看清跨轨时的玻璃折射与色散", color = GlassMuted, fontSize = 11.5.sp)
                }
                ExactLiquidGlassSwitch(
                    checked = s2,
                    onCheckedChange = { s2 = it; report(if (it) "已开启 LG" else "已关闭 LG") },
                    size = ExactGlassSwitchSize.LG,
                    accent = Color(0xff16a34a),
                    enabled = enabled,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("曜石黑 (Black · MD)", color = GlassInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("纯黑轨道配白磨砂胶囊，跨轨折射黑白高对比", color = GlassMuted, fontSize = 11.5.sp)
                }
                ExactLiquidGlassSwitch(
                    checked = sBlack,
                    onCheckedChange = { sBlack = it; report(if (it) "已开启 曜石黑" else "已关闭 曜石黑") },
                    size = ExactGlassSwitchSize.MD,
                    accent = Color(0xff171717),
                    enabled = enabled,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("紧凑尺寸 (SM · 22dp)", color = GlassInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("适配紧凑列表与小屏设置项", color = GlassMuted, fontSize = 11.5.sp)
                }
                ExactLiquidGlassSwitch(
                    checked = s3,
                    onCheckedChange = { s3 = it },
                    size = ExactGlassSwitchSize.SM,
                    accent = Color(0xffe11d48),
                    enabled = enabled,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Disabled · 禁用态", color = GlassMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("柔和去饱和不可操作", color = GlassMuted, fontSize = 11.5.sp)
                }
                ExactLiquidGlassSwitch(
                    checked = s4,
                    onCheckedChange = {},
                    size = ExactGlassSwitchSize.MD,
                    enabled = false,
                )
            }
        }
    }
}

@Composable
private fun LabExactGlassDateReel(draft: LabDraft, report: (String) -> Unit) {
    val mode = when (draft.state) {
        1 -> ExactDateReelMode.DATE
        2 -> ExactDateReelMode.TIME
        else -> ExactDateReelMode.DATETIME
    }
    val enabled = draft.state != 3
    var year by remember { mutableIntStateOf(2026) }
    var month by remember { mutableIntStateOf(12) }
    var day by remember { mutableIntStateOf(10) }
    var hour by remember { mutableIntStateOf(9) }
    var minute by remember { mutableIntStateOf(30) }

    val formatted = when (mode) {
        ExactDateReelMode.DATE -> "%04d-%02d-%02d".format(year, month, day)
        ExactDateReelMode.TIME -> "%02d:%02d".format(hour, minute)
        ExactDateReelMode.DATETIME -> "%04d-%02d-%02d  %02d:%02d".format(year, month, day, hour, minute)
    }

    LabStack {
        LabSectionCaption(
            "Turn · 3D 圆柱惯性日期滚轮",
            "20°/行 3D 鼓面透视 + 轻甩惯性滑行 + 年份越界橡皮筋回弹 + 点击上下行直达 + 70ms 交错入场",
        )
        ExactLiquidGlassCard(cornerRadius = 24.dp, contentPadding = PaddingValues(16.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("当前选中", color = GlassMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(formatted, color = GlassInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            ExactLiquidGlassDateReel(
                year = year,
                month = month,
                day = day,
                hour = hour,
                minute = minute,
                mode = mode,
                enabled = enabled,
                onChange = { y, m, d, h, min ->
                    year = y; month = m; day = d; hour = h; minute = min
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExactLiquidGlassButton(
                    onClick = {
                        year = 2026; month = 12; day = 10; hour = 9; minute = 0
                        report("已复位至 2026-12-10 09:00")
                    },
                    size = ExactGlassButtonSize.SM,
                    label = "复位时间",
                    enabled = enabled,
                )
                ExactLiquidGlassButton(
                    onClick = { report("已确认：$formatted") },
                    material = LiquidGlassMaterial.TINTED,
                    tintedColor = Color(0xff0ea5e9),
                    size = ExactGlassButtonSize.SM,
                    label = "确认选择",
                    enabled = enabled,
                )
            }
        }
    }
}

/**
 * Shared 13×7 40dp radial-faded studio grid backdrop matching liquidglass.onemorethink.dev docs hero cards.
 */
@Composable
private fun LabHeroStudioGridBackground(dark: Boolean) {
    val base = if (dark) Color(0xff14161b) else Color(0xfff0f1f4)
    val lineColor = if (dark) Color.White else Color.Black
    Canvas(Modifier.fillMaxSize().background(base)) {
        val cell = 40.dp.toPx()
        val cols = 13
        val rows = 7
        val gridW = cols * cell
        val gridH = rows * cell
        val ox = (size.width - gridW) * 0.5f
        val oy = (size.height - gridH) * 0.5f
        val stroke = 1.dp.toPx()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val dist = hypot((c - (cols - 1) / 2f) / (cols / 2f), (r - (rows - 1) / 2f) / (rows / 2f))
                val fade = ((1f - dist) / 0.45f).coerceIn(0f, 1f)
                if (fade <= 0.01f) continue
                val col = lineColor.copy(alpha = (if (dark) 0.14f else 0.10f) * fade)
                val x = ox + c * cell
                val y = oy + r * cell
                drawLine(col, Offset(x, y), Offset(x + cell, y), strokeWidth = stroke)
                drawLine(col, Offset(x, y), Offset(x, y + cell), strokeWidth = stroke)
            }
        }
    }
}

/**
 * 1:1 recreation of https://liquidglass.onemorethink.dev/docs/button-group (`glass-button-group-basic.tsx`).
 * - Hero stage: 4 nested glass bodies (dark Back reveal, shared Archive+Report white pill, clear Snooze reveal,
 *   More pill morphing smoothly into a frosted GlassMenu) + Quick tempo switch!
 * - Together & Apart + Separator/Text + Clear refraction over vivid color bands + SM/MD/LG + Vertical stack + Disabled.
 */
@Composable
private fun LabExactGlassButtonGroup(draft: LabDraft, report: (String) -> Unit) {
    val dark = glassIsDark
    val disabled = draft.state == 1
    val clearTint = draft.amount.coerceIn(0f, 1f)
    var quickTempo by remember { mutableStateOf(false) }
    var archived by remember { mutableStateOf(false) }
    var zoomPct by remember { mutableIntStateOf(100) }
    val tempo = if (quickTempo) ExactGlassTempo.QUICK else ExactGlassTempo.DEFAULT

    LabStack {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "组合操作",
                    color = GlassInk,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "按住图标展开名称，松开后收回。",
                    color = GlassMuted,
                    fontSize = 11.5.sp,
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ExactLiquidGlassSwitch(
                    checked = quickTempo,
                    onCheckedChange = { quickTempo = it },
                    size = ExactGlassSwitchSize.SM,
                )
                Text("Quick", color = GlassInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Exact Hero Stage from button-group.md: 4 separate glass bodies on the 13×7 radial-faded grid
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
                .clip(RoundedCornerShape(20.dp)),
            background = { LabHeroStudioGridBackground(dark) },
            overlays = {
                BoxWithConstraints(
                    Modifier.fillMaxSize().padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val showWords = maxWidth >= 392.dp && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.1f
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ExactLiquidGlassButtonGroupRow(tempo = tempo) {
                            // 1. Dark tinted Back button with 320ms reveal="Back"
                            ExactLiquidGlassButtonGroup(
                                size = ExactGlassButtonGroupSize.MD,
                                material = LiquidGlassMaterial.TINTED,
                                tintedColor = Color(0xff171717),
                                tintedContentColor = Color.White,
                                disabled = disabled,
                                tempo = tempo,
                            ) {
                                ExactLiquidGlassButtonGroupItem(
                                    onClick = { report("Back") },
                                    iconRes = R.drawable.ui_back,
                                    reveal = "返回",
                                )
                            }

                            // 2. Shared white tinted glass body: Archive + Report
                            ExactLiquidGlassButtonGroup(
                                size = ExactGlassButtonGroupSize.MD,
                                material = LiquidGlassMaterial.TINTED,
                                tintedColor = Color.White,
                                tintedContentColor = Color(0xff171717),
                                disabled = disabled,
                                tempo = tempo,
                            ) {
                                ExactLiquidGlassButtonGroupItem(
                                    onClick = {
                                        archived = !archived
                                        report(if (archived) "Archived" else "Archive")
                                    },
                                    iconRes = R.drawable.lg_archive,
                                    label = if (showWords) (if (archived) "Archived" else "Archive") else null,
                                    reveal = if (!showWords) (if (archived) "已归档" else "归档") else null,
                                )
                                ExactLiquidGlassButtonGroupItem(
                                    onClick = { report("Report") },
                                    iconRes = R.drawable.lg_flag,
                                    label = if (showWords) "Report" else null,
                                    reveal = if (!showWords) "举报" else null,
                                )
                            }

                            // 3. Clear refracting glass body: Snooze with reveal="Snooze"
                            ExactLiquidGlassButtonGroup(
                                size = ExactGlassButtonGroupSize.MD,
                                material = LiquidGlassMaterial.CLEAR,
                                tint = (clearTint * 0.45f).coerceIn(0f, 1f),
                                disabled = disabled,
                                tempo = tempo,
                            ) {
                                ExactLiquidGlassButtonGroupItem(
                                    onClick = { report("Snooze") },
                                    iconRes = R.drawable.record_clock,
                                    reveal = "稍后",
                                )
                            }

                            // 4. White tinted glass body that grows & pours into the frosted GlassMenu!
                            ExactLiquidGlassMenuButtonGroup(
                                iconRes = R.drawable.call_more,
                                contentDescriptionText = "More",
                                size = ExactGlassButtonGroupSize.MD,
                                material = LiquidGlassMaterial.TINTED,
                                tintedColor = Color.White,
                                tintedContentColor = Color(0xff171717),
                                disabled = disabled,
                                tempo = tempo,
                                entries = listOf(
                                    ExactGlassMenuEntry("Mark as read", R.drawable.channel_selected) { report("Mark as read") },
                                    ExactGlassMenuEntry("Add label", R.drawable.lg_tag) { report("Add label") },
                                    ExactGlassMenuEntry("Mute thread", R.drawable.call_mute) { report("Mute thread") },
                                    ExactGlassMenuEntry("Delete", R.drawable.keypad_delete, destructive = true, separatorBefore = true) {
                                        report("Delete")
                                    },
                                ),
                            )
                        }
                    }
                }
            },
        )

        Spacer(Modifier.height(6.dp))
        LabSectionCaption(
            "Clear Refraction · Separator & Text (tint=${(clearTint * 100).roundToInt()}%)",
            "拖上方滑条调透明玻璃遮罩；彩带网格上直观看到整组共享透镜边缘折射、分隔线与静态计数文字",
        )
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(20.dp)),
            background = {
                val base = GlassCanvas
                Canvas(Modifier.fillMaxSize().background(base)) {
                    val bands = listOf(Color(0xff38bdf8), Color(0xff818cf8), Color(0xfff472b6), Color(0xfffbbf24), Color(0xff34d399))
                    val bw = size.width / bands.size
                    bands.forEachIndexed { idx, color ->
                        drawRect(
                            Brush.verticalGradient(
                                listOf(color.copy(alpha = if (dark) 0.55f else 0.44f), color.copy(alpha = if (dark) 0.25f else 0.20f)),
                            ),
                            topLeft = Offset(idx * bw, 0f),
                            size = Size(bw + 1f, size.height),
                        )
                    }
                    val step = 28.dp.toPx()
                    val grid = if (dark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.14f)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        y += step
                    }
                }
            },
            overlays = {
                Column(
                    Modifier.fillMaxSize().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ExactLiquidGlassButtonGroup(
                        size = ExactGlassButtonGroupSize.MD,
                        material = LiquidGlassMaterial.CLEAR,
                        tint = (clearTint * 0.4f).coerceIn(0f, 1f),
                        disabled = disabled,
                        tempo = tempo,
                    ) {
                        ExactLiquidGlassButtonGroupItem(
                            onClick = { zoomPct = (zoomPct - 10).coerceAtLeast(50); report("Zoom $zoomPct%") },
                            label = "−",
                        )
                        ExactLiquidGlassButtonGroupSeparator()
                        ExactLiquidGlassButtonGroupText("$zoomPct%")
                        ExactLiquidGlassButtonGroupSeparator()
                        ExactLiquidGlassButtonGroupItem(
                            onClick = { zoomPct = (zoomPct + 10).coerceAtMost(200); report("Zoom $zoomPct%") },
                            label = "+",
                        )
                    }
                    ExactLiquidGlassButtonGroup(
                        size = ExactGlassButtonGroupSize.MD,
                        material = LiquidGlassMaterial.TINTED,
                        tintedColor = Color(0xff007aff),
                        tintedContentColor = Color.White,
                        disabled = disabled,
                        tempo = tempo,
                    ) {
                        ExactLiquidGlassButtonGroupItem(onClick = { report("Reply") }, label = "Reply")
                        ExactLiquidGlassButtonGroupSeparator()
                        ExactLiquidGlassButtonGroupItem(onClick = { report("Forward") }, label = "Forward")
                    }
                }
            },
        )

        Spacer(Modifier.height(6.dp))
        LabSectionCaption("Sizes (SM 32dp / MD 40dp / LG 48dp) & Vertical Stack", "纵向堆叠使用同心圆角 (16/20/24dp) 与单行阴影比例")
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExactLiquidGlassButtonGroup(size = ExactGlassButtonGroupSize.SM, disabled = disabled, tempo = tempo) {
                    ExactLiquidGlassButtonGroupItem(onClick = { report("SM Cut") }, label = "Cut")
                    ExactLiquidGlassButtonGroupSeparator()
                    ExactLiquidGlassButtonGroupItem(onClick = { report("SM Copy") }, label = "Copy")
                }
                ExactLiquidGlassButtonGroup(size = ExactGlassButtonGroupSize.MD, disabled = disabled, tempo = tempo) {
                    ExactLiquidGlassButtonGroupItem(onClick = { report("MD Cut") }, label = "Cut")
                    ExactLiquidGlassButtonGroupSeparator()
                    ExactLiquidGlassButtonGroupItem(onClick = { report("MD Copy") }, label = "Copy")
                }
                ExactLiquidGlassButtonGroup(size = ExactGlassButtonGroupSize.LG, disabled = disabled, tempo = tempo) {
                    ExactLiquidGlassButtonGroupItem(onClick = { report("LG Cut") }, label = "Cut")
                    ExactLiquidGlassButtonGroupSeparator()
                    ExactLiquidGlassButtonGroupItem(onClick = { report("LG Copy") }, label = "Copy")
                }
            }

            ExactLiquidGlassButtonGroup(
                orientation = ExactGlassButtonGroupOrientation.VERTICAL,
                size = ExactGlassButtonGroupSize.MD,
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color.White,
                tintedContentColor = Color(0xff171717),
                disabled = disabled,
                tempo = tempo,
            ) {
                ExactLiquidGlassButtonGroupItem(
                    onClick = { report("Vertical Archive") },
                    iconRes = R.drawable.lg_archive,
                    contentDescriptionText = "Archive",
                )
                ExactLiquidGlassButtonGroupSeparator()
                ExactLiquidGlassButtonGroupItem(
                    onClick = { report("Vertical Report") },
                    iconRes = R.drawable.lg_flag,
                    contentDescriptionText = "Report",
                )
                ExactLiquidGlassButtonGroupSeparator()
                ExactLiquidGlassButtonGroupItem(
                    onClick = { report("Vertical Snooze") },
                    iconRes = R.drawable.record_clock,
                    contentDescriptionText = "Snooze",
                )
            }
        }
    }
}

/**
 * 1:1 recreation of https://liquidglass.onemorethink.dev/docs/input (`glass-input-basic.tsx` + droplet demo).
 * - Hero stage: Email field (`size=lg`, `clearable=false`, leading mail icon) + blue tinted Subscribe button
 *   (letter-by-letter `GlassSwap` to `Subscribed`), with exact 200ms Lué horizontal shake & spring blurred error pill!
 * - Clearable droplet stage: type text to watch the AGSL smooth-union clear droplet pinch off (`omega=5, zeta=0.72`)
 *   and melt back in (`omega=13, zeta=0.70`) on clear!
 * - Adornments (`https://` / `.com`), SM / MD / LG sizes, Tinted & Disabled states.
 */
@Composable
private fun LabExactGlassInput(draft: LabDraft, report: (String) -> Unit) {
    val dark = glassIsDark
    val animationsEnabled = glassAnimationsEnabled()
    val enabled = draft.state == 0
    val heroTint = draft.amount.coerceIn(0f, 1f)
    val placeholderHint = draft.text.ifBlank { "you@example.com" }

    var email by remember { mutableStateOf("") }
    var subscribed by remember { mutableStateOf(false) }
    val emailFieldState = rememberExactGlassFieldState()
    var narrowErrorShown by remember { mutableStateOf(false) }

    var dropletText by remember { mutableStateOf("hollis@example.com") }
    var siteText by remember { mutableStateOf("liquidglass") }
    var searchText by remember { mutableStateOf("") }
    var passwordText by remember { mutableStateOf("secret123") }
    var tintedText by remember { mutableStateOf("Dark glass") }

    fun submitEmail() {
        when (ExactGlassInputMath.validateEmail(email)) {
            ExactEmailValidity.EMPTY -> {
                subscribed = false
                emailFieldState.triggerError("Enter your email address.", shake = true, animate = animationsEnabled)
            }
            ExactEmailValidity.INVALID -> {
                subscribed = false
                emailFieldState.triggerError("Enter a valid email address.", shake = true, animate = animationsEnabled)
            }
            ExactEmailValidity.VALID -> {
                emailFieldState.clearError()
                subscribed = true
                report("Subscribed: $email")
            }
        }
    }

    LabStack {
        var quickText by remember { mutableStateOf("") }
        ExactLiquidGlassInput(
            value = quickText, onValueChange = { quickText = it },
            placeholder = "输入文字，试试右侧清除按钮", modifier = Modifier.fillMaxWidth(),
            tint = heroTint,
        )
        LabSectionCaption("邮箱订阅", "输入邮箱并提交，查看校验和错误提示。")
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(20.dp)),
            background = { LabHeroStudioGridBackground(dark) },
            overlays = {
                BoxWithConstraints(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val sideBySide = maxWidth >= 332.dp
                    val subscribeShiftY by animateDpAsState(
                        targetValue = if (!sideBySide && narrowErrorShown) 44.dp else 0.dp,
                        animationSpec = tween(250, easing = ExactGlassInputMath.DROPLET_EASING),
                        label = "narrow-subscribe-shift",
                    )
                    val blueAccent = if (dark) Color(0xff0a84ff) else Color(0xff007aff)

                    if (sideBySide) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            ExactLiquidGlassField(
                                state = emailFieldState,
                                label = "Email",
                                modifier = Modifier.weight(1f),
                                onErrorShownChange = { narrowErrorShown = it },
                            ) {
                                ExactLiquidGlassInput(
                                    value = email,
                                    onValueChange = {
                                        email = it
                                        if (subscribed) subscribed = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = placeholderHint,
                                    size = ExactGlassInputSize.LG,
                                    clearable = false,
                                    tint = heroTint,
                                    blur = 3.5.dp,
                                    enabled = enabled,
                                    start = {
                                        Image(
                                            painter = painterResource(R.drawable.lg_mail),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            colorFilter = ColorFilter.tint(if (dark) Color.White else Color(0xff171717)),
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submitEmail() }),
                                )
                            }
                            ExactLiquidGlassButton(
                                onClick = ::submitEmail,
                                material = LiquidGlassMaterial.TINTED,
                                tintedColor = blueAccent,
                                tintedContentColor = Color.White,
                                size = ExactGlassButtonSize.LG,
                                enabled = enabled,
                                label = if (subscribed) "Subscribed" else "Subscribe",
                            )
                        }
                    } else {
                        Column(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            ExactLiquidGlassField(
                                state = emailFieldState,
                                label = "Email",
                                modifier = Modifier.fillMaxWidth(),
                                onErrorShownChange = { narrowErrorShown = it },
                            ) {
                                ExactLiquidGlassInput(
                                    value = email,
                                    onValueChange = {
                                        email = it
                                        if (subscribed) subscribed = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = placeholderHint,
                                    size = ExactGlassInputSize.LG,
                                    clearable = false,
                                    tint = heroTint,
                                    blur = 3.5.dp,
                                    enabled = enabled,
                                    start = {
                                        Image(
                                            painter = painterResource(R.drawable.lg_mail),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            colorFilter = ColorFilter.tint(if (dark) Color.White else Color(0xff171717)),
                                        )
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { submitEmail() }),
                                )
                            }
                            Box(Modifier.graphicsLayer { translationY = subscribeShiftY.toPx() }) {
                                ExactLiquidGlassButton(
                                    onClick = ::submitEmail,
                                    material = LiquidGlassMaterial.TINTED,
                                    tintedColor = blueAccent,
                                    tintedContentColor = Color.White,
                                    size = ExactGlassButtonSize.LG,
                                    enabled = enabled,
                                    label = if (subscribed) "Subscribed" else "Subscribe",
                                )
                            }
                        }
                    }
                }
            },
        )

        // One-tap validation presets for fast QA on touch/small screens
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ExactLiquidGlassButton(
                onClick = { email = ""; submitEmail() },
                size = ExactGlassButtonSize.SM,
                label = "空值报错",
                enabled = enabled,
            )
            ExactLiquidGlassButton(
                onClick = { email = "abc"; submitEmail() },
                size = ExactGlassButtonSize.SM,
                label = "格式报错",
                enabled = enabled,
            )
            ExactLiquidGlassButton(
                onClick = { email = "test@example.com"; submitEmail() },
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xff16a34a),
                size = ExactGlassButtonSize.SM,
                label = "有效邮箱",
                enabled = enabled,
            )
        }

        Spacer(Modifier.height(6.dp))
        LabSectionCaption(
            "Droplet · 液态液滴分离清除按钮 (clearable = true)",
            "有文字时尾部通过 AGSL 液态桥分离出圆形 × 液滴 (omega=5, zeta=0.72)；点击 × 清除后快速熔回主胶囊 (omega=13, zeta=0.70)",
        )
        GlassBackdropBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .clip(RoundedCornerShape(20.dp)),
            background = {
                val base = GlassCanvas
                Canvas(Modifier.fillMaxSize().background(base)) {
                    val bands = listOf(Color(0xff38bdf8), Color(0xff818cf8), Color(0xfff472b6), Color(0xfffbbf24), Color(0xff34d399))
                    val bw = size.width / bands.size
                    bands.forEachIndexed { idx, color ->
                        drawRect(
                            Brush.verticalGradient(
                                listOf(color.copy(alpha = if (dark) 0.52f else 0.42f), color.copy(alpha = if (dark) 0.24f else 0.18f)),
                            ),
                            topLeft = Offset(idx * bw, 0f),
                            size = Size(bw + 1f, size.height),
                        )
                    }
                    val step = 28.dp.toPx()
                    val grid = if (dark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.14f)
                    var x = 0f
                    while (x < size.width) {
                        drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        y += step
                    }
                }
            },
            overlays = {
                Column(
                    Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ExactLiquidGlassInput(
                        value = dropletText,
                        onValueChange = { dropletText = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "Email",
                        size = ExactGlassInputSize.MD,
                        clearable = true,
                        tint = heroTint,
                        blur = 3.5.dp,
                        enabled = enabled,
                        onClear = { report("已清除并熔回液滴") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExactLiquidGlassButton(
                            onClick = { dropletText = "hollis@example.com" },
                            size = ExactGlassButtonSize.SM,
                            label = "填入分离液滴",
                            enabled = enabled,
                        )
                        ExactLiquidGlassButton(
                            onClick = { dropletText = "" },
                            size = ExactGlassButtonSize.SM,
                            label = "清空熔回主胶囊",
                            enabled = enabled,
                        )
                    }
                }
            },
        )

        Spacer(Modifier.height(6.dp))
        LabSectionCaption("Start / End 前后缀与多尺寸 (SM 32dp / MD 40dp / LG 48dp)", "前后缀点击自动聚焦；同时对比着色与禁用态")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ExactLiquidGlassInput(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "Search (SM · 32dp)",
                size = ExactGlassInputSize.SM,
                enabled = enabled,
                start = {
                    Image(
                        painter = painterResource(R.drawable.ui_search),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        colorFilter = ColorFilter.tint(GlassInk),
                    )
                },
            )
            ExactLiquidGlassInput(
                value = siteText,
                onValueChange = { siteText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "example",
                size = ExactGlassInputSize.MD,
                enabled = enabled,
                start = { Text("https://", color = GlassInk, fontSize = 14.sp) },
                end = { Text(".com", color = GlassInk, fontSize = 14.sp) },
            )
            ExactLiquidGlassInput(
                value = passwordText,
                onValueChange = { passwordText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "Password (LG · 48dp)",
                size = ExactGlassInputSize.LG,
                enabled = enabled,
                visualTransformation = PasswordVisualTransformation(),
                start = {
                    Image(
                        painter = painterResource(R.drawable.directory_lock),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        colorFilter = ColorFilter.tint(GlassInk),
                    )
                },
            )
            ExactLiquidGlassInput(
                value = tintedText,
                onValueChange = { tintedText = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "Tinted glass input",
                size = ExactGlassInputSize.MD,
                material = LiquidGlassMaterial.TINTED,
                tintedColor = Color(0xff171717),
                tintedContentColor = Color.White,
                enabled = enabled,
            )
            ExactLiquidGlassInput(
                value = "Disabled frosted input",
                onValueChange = {},
                modifier = Modifier.fillMaxWidth(),
                size = ExactGlassInputSize.MD,
                enabled = false,
            )
        }
    }
}
