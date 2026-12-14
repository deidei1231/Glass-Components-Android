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

internal val controlSamples = listOf(
    glassSample("Checkbox", "玻璃复选框", "透镜下的勾选笔画与弹性反馈", ShowcaseCategory.FORM,
        R.drawable.channel_selected, 0xff1378f2, "GlassControls", listOf("可用", "禁用")) { draft, _ ->
        LabStack {
            SamplePanel("同步内容") {
                Column(Modifier.fillMaxWidth()) {
                    listOf("照片", "视频", "文档").forEachIndexed { i, label ->
                        var value by remember { mutableStateOf(i != 1) }
                        ExactLiquidGlassCheckbox(value, { value = it }, label, Modifier.fillMaxWidth(), draft.state == 0)
                    }
                }
            }
        }
    },
    glassSample("Badge", "流动徽章", "短文字循环穿过玻璃透镜", ShowcaseCategory.SURFACE,
        R.drawable.lg_tag, 0xffdb4678, "GlassControls", listOf("流动", "静止"), LabDraft(text = "LIVE")) { draft, _ ->
        LabStack {
            SamplePanel("直播频道") {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("深夜电台", color = GlassInk, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    ExactLiquidGlassBadge(draft.text, accent = Color(0xffd83060), moving = draft.state == 0)
                }
            }
        }
    },
    glassSample("Accordion", "折叠面板", "胶囊展开为卡片，逐项切换", ShowcaseCategory.SURFACE,
        R.drawable.lg_archive, 0xff9758cf, "GlassControls", listOf("胶囊", "分块")) { draft, _ ->
        val notes = listOf("清透玻璃会折射背景的图案。试着切换到几何网格，观察边缘线条的弯曲。",
            "磨砂玻璃能柔化背景细节，让文字更容易阅读。", "拖动后松开，玻璃沿着施力方向回弹，逐渐恢复原状。")
        var selected by remember { mutableStateOf<Int?>(0) }
        LabStack {
            ExactLiquidGlassAccordion(listOf("清透折射", "磨砂材质", "弹性反馈"), selected,
                { selected = it }, tiles = draft.state == 1) { Text(notes[it], color = GlassSecondary, lineHeight = 23.sp) }
        }
    },
    glassSample("Dialog", "玻璃对话框", "模态编辑、校验与警告确认", ShowcaseCategory.SURFACE,
        R.drawable.lg_mail, 0xff416bda, "GlassControls", listOf("编辑", "警告", "提交失败")) { draft, _ ->
        var name by remember { mutableStateOf("春季发布计划") }
        var edit by remember { mutableStateOf<String?>(null) }
        val alert = draft.state == 1
        LabStack {
            SamplePanel("项目") {
                Text(name, color = GlassInk, fontSize = 18.sp)
                ExactLiquidGlassButton({ edit = name }, label = if (alert) "恢复默认" else "重命名", tint = .65f)
            }
        }
        edit?.let { value ->
            ExactLiquidGlassDialog(if (alert) "恢复默认名称？" else "重命名项目", { edit = null }, {
                delay(650)
                check(draft.state != 2)
                name = if (alert) "未命名" else value.trim()
            }, confirmLabel = if (alert) "恢复" else "保存", alert = alert, valid = alert || value.isNotBlank()) {
                if (alert) Text("当前项目名称将被替换。", color = GlassSecondary)
                else {
                    Text("所有成员都能看到新名称。", color = GlassSecondary, fontSize = 14.sp, lineHeight = 21.sp)
                    ExactLiquidGlassInput(value, { edit = it }, Modifier.fillMaxWidth(), placeholder = "输入名称")
                    if (value.isBlank()) Text("名称不能为空", color = Color(0xffe54e42))
                }
            }
        }
    },
)
