package com.glasscomponents.android.demo

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.glasscomponents.android.glass.GlassBackdropBox
import com.glasscomponents.android.glass.GlassCanvas
import com.glasscomponents.android.glass.ProvideGlassTheme
import com.glasscomponents.android.glass.glassIsDark
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("glass-components-prefs", MODE_PRIVATE)
        setContent { GlassComponentsApp(preferences) }
    }
}

internal data class LabDraft(val state: Int = 0, val text: String = "", val amount: Float = 0.5f) {
    fun toJson(): JSONObject = JSONObject()
        .put("state", state)
        .put("text", text)
        .put("amount", amount.toDouble())
}

internal data class LabSample(
    val id: String,
    val title: String,
    val sources: List<String>,
    val entries: Set<String>,
    val states: List<String>,
    val initial: LabDraft = LabDraft(),
    val editableText: Boolean = false,
    val adjustable: Boolean = false,
    val draw: @Composable (LabDraft, (String) -> Unit) -> Unit,
)

internal fun readLabDraft(raw: String?, sample: LabSample): LabDraft {
    if (raw == null) return sample.initial
    return try {
        val json = JSONObject(raw)
        val amount = json.optDouble("amount", sample.initial.amount.toDouble()).toFloat()
        LabDraft(
            state = json.optInt("state", sample.initial.state).coerceIn(sample.states.indices),
            text = json.optString("text", sample.initial.text),
            amount = if (amount.isFinite()) amount.coerceIn(0f, 1f) else sample.initial.amount,
        )
    } catch (_: JSONException) {
        sample.initial
    }
}

@Composable
internal fun LabStack(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

private data class ViewportPreset(val label: String, val widthDp: Int? = null, val heightDp: Int? = null)

private val viewportPresets = listOf(
    ViewportPreset("当前屏幕"),
    ViewportPreset("紧凑小屏 · 280×420", 280, 420),
    ViewportPreset("标准手机 · 360×640", 360, 640),
    ViewportPreset("横屏 · 600×320", 600, 320),
)

private val showcaseBackdrops = listOf("流动光斑", "几何网格", "地图纹理", "纯净画布")

@Composable
private fun GlassComponentsApp(preferences: SharedPreferences) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var options by rememberSaveable { mutableStateOf(false) }
    var viewportIndex by rememberSaveable { mutableIntStateOf(preferences.getInt("viewport", 0).coerceIn(viewportPresets.indices)) }
    var fontScale by rememberSaveable { mutableFloatStateOf(preferences.getFloat("font", 1f).coerceIn(0.85f, 2f)) }
    var dark by rememberSaveable { mutableStateOf(preferences.getBoolean("dark", false)) }
    var backdropIndex by rememberSaveable { mutableIntStateOf(preferences.getInt("backdrop", 0).coerceIn(showcaseBackdrops.indices)) }

    val selected = labLiquidGlassSamples.firstOrNull { it.id == selectedId }
    val viewport = viewportPresets[viewportIndex]
    val report: (String) -> Unit = { message ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    fun goBack() {
        selectedId = null
        options = false
    }

    BackHandler(selected != null) { goBack() }

    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(padding)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected != null) {
                        TextButton(onClick = ::goBack) { Text("返回") }
                    }
                    Text(
                        text = selected?.title ?: "Glass Components",
                        modifier = Modifier.weight(1f),
                        style = if (selected != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = {
                        dark = !dark
                        preferences.edit().putBoolean("dark", dark).apply()
                    }) {
                        Text(if (dark) "浅色" else "深色")
                    }
                    if (selected != null) {
                        TextButton(onClick = { options = !options }) {
                            Text(if (options) "收起" else "调参")
                        }
                    }
                }
                HorizontalDivider()

                if (selected == null) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("查找 Liquid Glass 组件") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                    )
                    val matches = labLiquidGlassSamples.filter { sample ->
                        val needle = query.trim()
                        needle.isEmpty() ||
                            sample.title.contains(needle, ignoreCase = true) ||
                            sample.sources.any { it.contains(needle, ignoreCase = true) }
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(matches, key = { it.id }) { sample ->
                            ListItem(
                                headlineContent = { Text(sample.title) },
                                supportingContent = { Text(sample.sources.joinToString(" · ")) },
                                trailingContent = { Text("打开", color = MaterialTheme.colorScheme.primary) },
                                modifier = Modifier.clickable(role = Role.Button) {
                                    selectedId = sample.id
                                    options = false
                                },
                            )
                            HorizontalDivider()
                        }
                        if (matches.isEmpty()) {
                            item { Text("没有匹配的组件", Modifier.padding(16.dp)) }
                        }
                    }
                } else {
                    key(selected.id) {
                        val draftKey = "draft.${selected.id}"
                        var draft by remember { mutableStateOf(readLabDraft(preferences.getString(draftKey, null), selected)) }
                        var resetCount by remember { mutableIntStateOf(0) }
                        fun change(value: LabDraft) {
                            draft = value
                            preferences.edit().putString(draftKey, value.toJson().toString()).apply()
                        }
                        if (options) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 228.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp),
                            ) {
                                Row {
                                    ChoiceMenu(viewport.label, viewportPresets.map { it.label }) { idx ->
                                        viewportIndex = idx
                                        preferences.edit().putInt("viewport", idx).apply()
                                    }
                                    ChoiceMenu("背景·${showcaseBackdrops[backdropIndex]}", showcaseBackdrops) { idx ->
                                        backdropIndex = idx
                                        preferences.edit().putInt("backdrop", idx).apply()
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("字号 ${(fontScale * 100).roundToInt()}%")
                                    Slider(
                                        value = fontScale,
                                        onValueChange = {
                                            fontScale = it
                                            preferences.edit().putFloat("font", it).apply()
                                        },
                                        valueRange = 0.85f..2f,
                                        modifier = Modifier.weight(1f).padding(start = 12.dp),
                                    )
                                }
                                Row {
                                    if (selected.states.size > 1) {
                                        ChoiceMenu(selected.states[draft.state], selected.states) { change(draft.copy(state = it)) }
                                    }
                                    TextButton(onClick = {
                                        preferences.edit().remove(draftKey).apply()
                                        draft = selected.initial
                                        resetCount++
                                        report("样例已重置")
                                    }) { Text("重置样例") }
                                }
                                if (selected.editableText) {
                                    OutlinedTextField(
                                        value = draft.text,
                                        onValueChange = { change(draft.copy(text = it)) },
                                        label = { Text("样例文案") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                if (selected.adjustable) {
                                    Text("透明度 / 数值 ${(draft.amount * 100).roundToInt()}%")
                                    Slider(draft.amount, { change(draft.copy(amount = it)) })
                                }
                            }
                            HorizontalDivider()
                        }

                        ShowcaseViewport(
                            viewport = viewport,
                            fontScale = fontScale,
                            dark = dark,
                            backdropIndex = backdropIndex,
                            modifier = Modifier.weight(1f),
                        ) {
                            key(resetCount) { selected.draw(draft, report) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceMenu(label: String, choices: List<String>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(label) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEachIndexed { idx, choice ->
                DropdownMenuItem(
                    text = { Text(choice) },
                    onClick = {
                        expanded = false
                        onSelect(idx)
                    },
                )
            }
        }
    }
}

@Composable
private fun ShowcaseViewport(
    viewport: ViewportPreset,
    fontScale: Float,
    dark: Boolean,
    backdropIndex: Int,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val outline = MaterialTheme.colorScheme.outlineVariant
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width = viewport.widthDp?.dp?.coerceAtMost(maxWidth) ?: maxWidth
        val height = viewport.heightDp?.dp?.coerceAtMost(maxHeight) ?: maxHeight
        val shape = RoundedCornerShape(if (viewport.widthDp == null) 0.dp else 12.dp)
        Box(Modifier.size(width, height).clip(shape).border(if (viewport.widthDp == null) 0.dp else 1.dp, outline, shape)) {
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                ProvideGlassTheme(dark = dark) {
                    GlassBackdropBox(
                        modifier = Modifier.fillMaxSize(),
                        background = { ShowcaseBackdropScene(backdropIndex, glassIsDark) },
                        overlays = { Box(Modifier.fillMaxSize()) { content() } },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShowcaseBackdropScene(backdropIndex: Int, dark: Boolean) {
    val base = GlassCanvas
    if (backdropIndex == 3) {
        Box(Modifier.fillMaxSize().background(base))
        return
    }
    Canvas(Modifier.fillMaxSize().background(base)) {
        val w = size.width
        val h = size.height
        when (backdropIndex) {
            0 -> {
                drawCircle(
                    Brush.radialGradient(
                        0f to (if (dark) Color(0x663b82f6) else Color(0x523b82f6)),
                        0.65f to (if (dark) Color(0x226366f1) else Color(0x1f60a5fa)),
                        1f to Color.Transparent,
                        center = Offset(w * 0.18f, h * 0.16f),
                        radius = w * 0.68f,
                    ),
                    radius = w * 0.68f,
                    center = Offset(w * 0.18f, h * 0.16f),
                )
                drawCircle(
                    Brush.radialGradient(
                        0f to (if (dark) Color(0x59ec4899) else Color(0x45f472b6)),
                        0.6f to (if (dark) Color(0x1ff97316) else Color(0x1efb923c)),
                        1f to Color.Transparent,
                        center = Offset(w * 0.85f, h * 0.34f),
                        radius = w * 0.62f,
                    ),
                    radius = w * 0.62f,
                    center = Offset(w * 0.85f, h * 0.34f),
                )
                drawCircle(
                    Brush.radialGradient(
                        0f to (if (dark) Color(0x5910b981) else Color(0x4214b8a6)),
                        0.65f to (if (dark) Color(0x1f06b6d4) else Color(0x1c38bdf8)),
                        1f to Color.Transparent,
                        center = Offset(w * 0.30f, h * 0.72f),
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.30f, h * 0.72f),
                )
                drawCircle(
                    Brush.radialGradient(
                        0f to (if (dark) Color(0x4cf59e0b) else Color(0x3afbbf24)),
                        1f to Color.Transparent,
                        center = Offset(w * 0.82f, h * 0.84f),
                        radius = w * 0.54f,
                    ),
                    radius = w * 0.54f,
                    center = Offset(w * 0.82f, h * 0.84f),
                )
                val lineCol = if (dark) Color.White.copy(alpha = 0.08f) else Color(0xff1e293b).copy(alpha = 0.07f)
                val step = 36.dp.toPx()
                var y = step
                while (y < h) {
                    drawLine(lineCol, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                    y += step
                }
            }
            1 -> {
                val stripeColors = listOf(Color(0xff3b82f6), Color(0xff06b6d4), Color(0xff10b981), Color(0xfff59e0b), Color(0xffef4444), Color(0xff8b5cf6))
                val bandH = h / stripeColors.size
                stripeColors.forEachIndexed { idx, c ->
                    drawRect(
                        c.copy(alpha = if (dark) 0.24f else 0.16f),
                        topLeft = Offset(0f, idx * bandH),
                        size = Size(w, bandH),
                    )
                }
                val gridCol = if (dark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.14f)
                val step = 24.dp.toPx()
                var x = 0f
                while (x < w) {
                    drawLine(gridCol, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
                    x += step
                }
                var y = 0f
                while (y < h) {
                    drawLine(gridCol, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                    y += step
                }
            }
            2 -> {
                drawRect(if (dark) Color(0xff111827) else Color(0xffeef2f6))
                drawRoundRect(
                    if (dark) Color(0xff14332a) else Color(0xffccebd9),
                    Offset(w * 0.06f, h * 0.10f), Size(w * 0.42f, h * 0.26f), CornerRadius(24.dp.toPx()),
                )
                drawRoundRect(
                    if (dark) Color(0xff172554) else Color(0xffbfdbfe),
                    Offset(w * 0.56f, h * 0.46f), Size(w * 0.38f, h * 0.34f), CornerRadius(32.dp.toPx()),
                )
                val road = if (dark) Color(0xff374151) else Color.White
                val highway = if (dark) Color(0xffd97706) else Color(0xfff59e0b)
                drawLine(road, Offset(0f, h * 0.22f), Offset(w, h * 0.38f), strokeWidth = 10.dp.toPx())
                drawLine(road, Offset(w * 0.32f, 0f), Offset(w * 0.46f, h), strokeWidth = 12.dp.toPx())
                drawLine(highway, Offset(0f, h * 0.64f), Offset(w, h * 0.50f), strokeWidth = 6.dp.toPx())
                drawCircle(Color(0xff3b82f6).copy(alpha = 0.28f), 42.dp.toPx(), Offset(w * 0.5f, h * 0.48f))
                drawCircle(Color(0xff2563eb), 8.dp.toPx(), Offset(w * 0.5f, h * 0.48f))
            }
        }
    }
}
