package com.glasscomponents.android.demo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscomponents.android.BuildConfig
import com.glasscomponents.android.R
import com.glasscomponents.android.glass.ExactDateReelMode
import com.glasscomponents.android.glass.ExactEmailValidity
import com.glasscomponents.android.glass.ExactGlassButtonGroupSize
import com.glasscomponents.android.glass.ExactGlassButtonSize
import com.glasscomponents.android.glass.ExactGlassInputMath
import com.glasscomponents.android.glass.ExactGlassInputSize
import com.glasscomponents.android.glass.ExactGlassMenuEntry
import com.glasscomponents.android.glass.ExactGlassSwitchSize
import com.glasscomponents.android.glass.ExactGlassTabOption
import com.glasscomponents.android.glass.ExactGlassTabsSize
import com.glasscomponents.android.glass.ExactLiquidGlassButton
import com.glasscomponents.android.glass.ExactLiquidGlassButtonGroup
import com.glasscomponents.android.glass.ExactLiquidGlassButtonGroupItem
import com.glasscomponents.android.glass.ExactLiquidGlassButtonGroupRow
import com.glasscomponents.android.glass.ExactLiquidGlassCard
import com.glasscomponents.android.glass.ExactLiquidGlassDateReel
import com.glasscomponents.android.glass.ExactLiquidGlassField
import com.glasscomponents.android.glass.ExactLiquidGlassInput
import com.glasscomponents.android.glass.ExactLiquidGlassMenuButtonGroup
import com.glasscomponents.android.glass.ExactLiquidGlassSlider
import com.glasscomponents.android.glass.ExactLiquidGlassSwitch
import com.glasscomponents.android.glass.ExactLiquidGlassTabs
import com.glasscomponents.android.glass.GlassBackdropBox
import com.glasscomponents.android.glass.GlassCanvas
import com.glasscomponents.android.glass.GlassInk
import com.glasscomponents.android.glass.GlassMuted
import com.glasscomponents.android.glass.LiquidGlassMaterial
import com.glasscomponents.android.glass.glassAnimationsEnabled
import com.glasscomponents.android.glass.glassIsDark
import com.glasscomponents.android.glass.rememberExactGlassFieldState
import kotlin.math.roundToInt

/**
 * Consumer-facing interactive Playground ("体验馆") harmonizing all 8 Liquid Glass components
 * into one cohesive smart-control + quick-compose + schedule experience.
 */
@Composable
internal fun GlassPlaygroundScreen(
    bottomInset: Dp,
    report: (String) -> Unit,
) {
    val dark = glassIsDark
    val animationsEnabled = glassAnimationsEnabled()
    var sceneTab by remember { mutableIntStateOf(0) }
    var brightness by remember { mutableFloatStateOf(0.72f) }
    var focusMode by remember { mutableStateOf(true) }
    var ambientLight by remember { mutableStateOf(true) }
    var silentMode by remember { mutableStateOf(false) }

    var inviteEmail by remember { mutableStateOf("") }
    var invited by remember { mutableStateOf(false) }
    val inviteField = rememberExactGlassFieldState()

    var hour by remember { mutableIntStateOf(21) }
    var minute by remember { mutableIntStateOf(30) }
    var savedReminder by remember { mutableStateOf(false) }

    fun sendInvite() {
        when (ExactGlassInputMath.validateEmail(inviteEmail)) {
            ExactEmailValidity.EMPTY -> {
                invited = false
                inviteField.triggerError("请输入接收邮箱", shake = true, animate = animationsEnabled)
            }
            ExactEmailValidity.INVALID -> {
                invited = false
                inviteField.triggerError("邮箱格式不正确", shake = true, animate = animationsEnabled)
            }
            ExactEmailValidity.VALID -> {
                inviteField.clearError()
                invited = true
                report("已发送邀请至 $inviteEmail")
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomInset),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            // 1. Smart Space Card (GlassCard + GlassTabs + GlassSlider + GlassSwitch including Black)
            ExactLiquidGlassCard(compactShadow = true, cornerRadius = 26.dp, contentPadding = PaddingValues(18.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("沉浸空间控制", color = GlassInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("组合体验 Card · Tabs · Slider · Switch", color = GlassMuted, fontSize = 12.sp)
                    }
                    Text(
                        "${(brightness * 100).roundToInt()}%",
                        color = GlassInk,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(14.dp))
                ExactLiquidGlassTabs(
                    options = listOf(
                        ExactGlassTabOption("专注"),
                        ExactGlassTabOption("放松"),
                        ExactGlassTabOption("夜间"),
                    ),
                    selectedIndex = sceneTab,
                    onSelect = {
                        sceneTab = it
                        brightness = when (it) {
                            0 -> 0.82f
                            1 -> 0.56f
                            else -> 0.24f
                        }
                        report("已切换场景：${listOf("专注", "放松", "夜间")[it]}")
                    },
                    size = ExactGlassTabsSize.MD,
                )
                Spacer(Modifier.height(10.dp))
                ExactLiquidGlassSlider(
                    value = brightness,
                    onValueChange = { brightness = it },
                    accent = if (dark) Color(0xff0a84ff) else Color(0xff007aff),
                )
                Spacer(Modifier.height(8.dp))
                PlaygroundSwitchRow(
                    title = "曜石黑专注开关",
                    subtitle = "纯黑轨道与透明折射滑块",
                    checked = focusMode,
                    accent = Color(0xff171717),
                    onCheckedChange = { focusMode = it; report(if (it) "专注模式已开启" else "专注模式已关闭") },
                )
                Spacer(Modifier.height(14.dp))
                PlaygroundSwitchRow(
                    title = "环境光自适应",
                    subtitle = "随背景亮度动态调整边缘高光",
                    checked = ambientLight,
                    accent = Color(0xff16a34a),
                    onCheckedChange = { ambientLight = it },
                )
                Spacer(Modifier.height(14.dp))
                PlaygroundSwitchRow(
                    title = "免打扰静音",
                    subtitle = "关闭非紧急通知提醒",
                    checked = silentMode,
                    accent = Color(0xffe11d48),
                    onCheckedChange = { silentMode = it },
                )
            }
        }

        item {
            // 2. Quick Actions & Invite Card (GlassButtonGroup + GlassMenu + GlassInput + GlassButton)
            ExactLiquidGlassCard(compactShadow = true, cornerRadius = 26.dp, contentPadding = PaddingValues(18.dp)) {
                Text("快捷操作与邮箱邀请", color = GlassInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text("组合体验 ButtonGroup · 流动菜单 · 液滴输入框", color = GlassMuted, fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))

                ExactLiquidGlassButtonGroupRow(modifier = Modifier.fillMaxWidth()) {
                    ExactLiquidGlassButtonGroup(
                        size = ExactGlassButtonGroupSize.MD,
                        material = LiquidGlassMaterial.TINTED,
                        tintedColor = Color(0xff171717),
                        tintedContentColor = Color.White,
                    ) {
                        ExactLiquidGlassButtonGroupItem(
                            onClick = { report("返回上一项") },
                            iconRes = R.drawable.ui_back,
                            reveal = "返回",
                        )
                    }
                    ExactLiquidGlassButtonGroup(
                        size = ExactGlassButtonGroupSize.MD,
                        material = LiquidGlassMaterial.TINTED,
                        tintedColor = Color.White,
                        tintedContentColor = Color(0xff171717),
                    ) {
                        ExactLiquidGlassButtonGroupItem(
                            onClick = { report("已归档") },
                            iconRes = R.drawable.lg_archive,
                            label = "归档",
                        )
                        ExactLiquidGlassButtonGroupItem(
                            onClick = { report("已标记") },
                            iconRes = R.drawable.lg_flag,
                            label = "标记",
                        )
                    }
                    ExactLiquidGlassMenuButtonGroup(
                        iconRes = R.drawable.call_more,
                        contentDescriptionText = "更多操作",
                        size = ExactGlassButtonGroupSize.MD,
                        entries = listOf(
                            ExactGlassMenuEntry("设为已读", R.drawable.channel_selected) { report("已设为已读") },
                            ExactGlassMenuEntry("添加标签", R.drawable.lg_tag) { report("已添加标签") },
                            ExactGlassMenuEntry("静音会话", R.drawable.call_mute) { report("已静音会话") },
                            ExactGlassMenuEntry("删除", R.drawable.keypad_delete, destructive = true, separatorBefore = true) {
                                report("已删除")
                            },
                        ),
                    )
                }

                Spacer(Modifier.height(16.dp))
                ExactLiquidGlassField(state = inviteField) {
                    ExactLiquidGlassInput(
                        value = inviteEmail,
                        onValueChange = {
                            inviteEmail = it
                            if (invited) invited = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "输入好友邮箱，如 hello@glass.app",
                        size = ExactGlassInputSize.MD,
                        clearable = true,
                        start = {
                            Image(
                                painter = painterResource(R.drawable.lg_mail),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                colorFilter = ColorFilter.tint(GlassInk),
                            )
                        },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    ExactLiquidGlassButton(
                        onClick = ::sendInvite,
                        material = LiquidGlassMaterial.TINTED,
                        tintedColor = if (dark) Color(0xff0a84ff) else Color(0xff007aff),
                        size = ExactGlassButtonSize.MD,
                        label = if (invited) "已发送" else "发送邀请",
                    )
                }
            }
        }

        item {
            // 3. Reminder Time Card (GlassCard + DateReel + GlassButton)
            ExactLiquidGlassCard(compactShadow = true, cornerRadius = 26.dp, contentPadding = PaddingValues(18.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column {
                        Text("定时提醒", color = GlassInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("3D 圆柱惯性滚轮", color = GlassMuted, fontSize = 12.sp)
                    }
                    Text(
                        "%02d:%02d".format(hour, minute),
                        color = GlassInk,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(8.dp))
                ExactLiquidGlassDateReel(
                    year = 2026,
                    month = 12,
                    day = 10,
                    hour = hour,
                    minute = minute,
                    mode = ExactDateReelMode.TIME,
                    onChange = { _, _, _, h, m ->
                        hour = h
                        minute = m
                        savedReminder = false
                    },
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    ExactLiquidGlassButton(
                        onClick = {
                            savedReminder = true
                            report("已设定 %02d:%02d 提醒".format(hour, minute))
                        },
                        material = LiquidGlassMaterial.TINTED,
                        tintedColor = Color(0xff171717),
                        size = ExactGlassButtonSize.SM,
                        label = if (savedReminder) "已设定" else "保存提醒",
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaygroundSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = GlassInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = GlassMuted, fontSize = 11.5.sp)
        }
        ExactLiquidGlassSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            size = ExactGlassSwitchSize.MD,
            accent = accent,
        )
    }
}

/**
 * Consumer-facing Appearance & Optics Studio ("外观") featuring live global glass transparency
 * customization, dark/light theme switch (black switch), studio backdrop picker, and font scale.
 */
@Composable
internal fun GlassAppearanceStudioScreen(
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    backdropIndex: Int,
    onBackdropChange: (Int) -> Unit,
    transparency: Float,
    customTransparency: Boolean,
    onTransparencyChange: (Float) -> Unit,
    onResetTransparency: () -> Unit,
    fontScale: Float,
    onFontScaleChange: (Float) -> Unit,
    bottomInset: Dp,
    report: (String) -> Unit,
) {
    var previewInput by remember { mutableStateOf("Liquid Glass") }
    var previewSwitch by remember { mutableStateOf(true) }

    val presetValues = listOf(0.15f, 0.40f, 0.70f, 0.95f)
    val activePreset = if (!customTransparency) {
        2
    } else {
        presetValues.indices.minByOrNull { kotlin.math.abs(presetValues[it] - transparency) } ?: 2
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottomInset),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            // 1. Live multi-component optical preview banner
            GlassBackdropBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(186.dp)
                    .clip(RoundedCornerShape(26.dp)),
                background = {
                    Canvas(Modifier.fillMaxSize().background(GlassCanvas)) {
                        val bands = listOf(
                            Color(0xff0a84ff),
                            Color(0xff5e5ce6),
                            Color(0xffff375f),
                            Color(0xffff9f0a),
                            Color(0xff30d158),
                        )
                        val bw = size.width / bands.size
                        bands.forEachIndexed { idx, color ->
                            drawRect(
                                Brush.verticalGradient(
                                    listOf(
                                        color.copy(alpha = if (dark) 0.62f else 0.50f),
                                        color.copy(alpha = if (dark) 0.30f else 0.22f),
                                    ),
                                ),
                                topLeft = Offset(idx * bw, 0f),
                                size = Size(bw + 1f, size.height),
                            )
                        }
                        val step = 26.dp.toPx()
                        val grid = if (dark) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.12f)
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
                    Box(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
                        ExactLiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 22.dp,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("实时透明度预览", color = GlassInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (customTransparency) "自定义通透度 ${(transparency * 100).roundToInt()}%"
                                        else "各组件使用默认 1:1 光学参数",
                                        color = GlassMuted,
                                        fontSize = 11.5.sp,
                                    )
                                }
                                ExactLiquidGlassSwitch(
                                    checked = previewSwitch,
                                    onCheckedChange = { previewSwitch = it },
                                    size = ExactGlassSwitchSize.SM,
                                    accent = Color(0xff171717),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ExactLiquidGlassInput(
                                    value = previewInput,
                                    onValueChange = { previewInput = it },
                                    modifier = Modifier.weight(1f),
                                    placeholder = "预览输入",
                                    size = ExactGlassInputSize.SM,
                                    clearable = true,
                                )
                                ExactLiquidGlassButton(
                                    onClick = { report("通透玻璃按钮点击") },
                                    material = LiquidGlassMaterial.CLEAR,
                                    tint = 0f,
                                    size = ExactGlassButtonSize.SM,
                                    label = "预览",
                                )
                            }
                        }
                    }
                },
            )
        }

        item {
            // 2. Global Glass Transparency Control Card
            ExactLiquidGlassCard(compactShadow = true, cornerRadius = 26.dp, contentPadding = PaddingValues(18.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("组件透明度", color = GlassInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            if (customTransparency) "全局生效 · 当前 ${(transparency * 100).roundToInt()}%（越高越通透）"
                            else "当前为 1:1 默认光学 · 拖动滑块开启自定义",
                            color = GlassMuted,
                            fontSize = 11.5.sp,
                        )
                    }
                    if (customTransparency) {
                        ExactLiquidGlassButton(
                            onClick = {
                                onResetTransparency()
                                report("已恢复各组件默认透明度")
                            },
                            size = ExactGlassButtonSize.SM,
                            label = "恢复默认",
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                ExactLiquidGlassSlider(
                    value = transparency,
                    onValueChange = onTransparencyChange,
                    accent = if (dark) Color(0xff0a84ff) else Color(0xff007aff),
                )
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("浓磨砂", color = GlassMuted, fontSize = 11.sp)
                    Text("${(transparency * 100).roundToInt()}%", color = GlassInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("纯水晶", color = GlassMuted, fontSize = 11.sp)
                }
                Spacer(Modifier.height(12.dp))
                ExactLiquidGlassTabs(
                    options = listOf(
                        ExactGlassTabOption("浓磨砂"),
                        ExactGlassTabOption("柔磨砂"),
                        ExactGlassTabOption("通透"),
                        ExactGlassTabOption("纯水晶"),
                    ),
                    selectedIndex = activePreset,
                    onSelect = { idx ->
                        onTransparencyChange(presetValues[idx])
                        report("组件透明度：${(presetValues[idx] * 100).roundToInt()}%")
                    },
                    size = ExactGlassTabsSize.SM,
                )
            }
        }

        item {
            // 3. Appearance & Backdrop Studio Card
            ExactLiquidGlassCard(compactShadow = true, cornerRadius = 26.dp, contentPadding = PaddingValues(18.dp)) {
                Text("外观与环境背景", color = GlassInk, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                PlaygroundSwitchRow(
                    title = "深色外观",
                    subtitle = "切换全应用深浅色玻璃与高光曲线",
                    checked = dark,
                    accent = Color(0xff171717),
                    onCheckedChange = {
                        onDarkChange(it)
                        report(if (it) "已切换深色外观" else "已切换浅色外观")
                    },
                )
                Spacer(Modifier.height(16.dp))
                Text("环境背景纹理", color = GlassInk, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                ExactLiquidGlassTabs(
                    options = listOf(
                        ExactGlassTabOption("纯净"),
                        ExactGlassTabOption("光斑"),
                        ExactGlassTabOption("网格"),
                        ExactGlassTabOption("地图"),
                    ),
                    selectedIndex = backdropIndex,
                    onSelect = {
                        onBackdropChange(it)
                        report("背景已切换：${listOf("纯净画布", "流动光斑", "几何网格", "地图纹理")[it]}")
                    },
                    size = ExactGlassTabsSize.SM,
                )
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("界面字号", color = GlassInk, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("${(fontScale * 100).roundToInt()}%", color = GlassMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                ExactLiquidGlassSlider(
                    value = ((fontScale - 0.85f) / 0.65f).coerceIn(0f, 1f),
                    onValueChange = { onFontScaleChange(0.85f + it * 0.65f) },
                    accent = Color(0xff171717),
                )
            }
        }

        item {
            Text(
                text = "Glass Components v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                color = GlassMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
