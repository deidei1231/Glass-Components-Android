package com.glasscomponents.android.demo

import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.glasscomponents.android.R
import com.glasscomponents.android.glass.ExactGlassButtonGroupSize
import com.glasscomponents.android.glass.ExactGlassButtonSize
import com.glasscomponents.android.glass.ExactGlassInputSize
import com.glasscomponents.android.glass.ExactGlassMenuEntry
import com.glasscomponents.android.glass.ExactGlassTabOption
import com.glasscomponents.android.glass.ExactGlassTabsSize
import com.glasscomponents.android.glass.ExactLiquidGlassButton
import com.glasscomponents.android.glass.ExactLiquidGlassButtonGroup
import com.glasscomponents.android.glass.ExactLiquidGlassButtonGroupItem
import com.glasscomponents.android.glass.ExactLiquidGlassButtonGroupRow
import com.glasscomponents.android.glass.ExactLiquidGlassCard
import com.glasscomponents.android.glass.ExactLiquidGlassInput
import com.glasscomponents.android.glass.ExactLiquidGlassMenuButtonGroup
import com.glasscomponents.android.glass.ExactLiquidGlassSlider
import com.glasscomponents.android.glass.ExactLiquidGlassTabs
import com.glasscomponents.android.glass.GlassBackdropBox
import com.glasscomponents.android.glass.GlassCanvas
import com.glasscomponents.android.glass.GlassInk
import com.glasscomponents.android.glass.GlassMuted
import com.glasscomponents.android.glass.LiquidGlassMaterial
import com.glasscomponents.android.glass.ProvideGlassTheme
import com.glasscomponents.android.glass.glassIsDark
import com.glasscomponents.android.glass.rememberGlassHaptic
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val preferences = getSharedPreferences("glass-components-prefs", MODE_PRIVATE)
        setContent { GlassComponentsApp(preferences) }
    }
}

internal enum class ShowcaseCategory(val label: String) {
    ALL("全部"),
    INTERACTION("交互"),
    FORM("表单"),
    SURFACE("容器"),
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
    val shortTitle: String,
    val englishName: String,
    val tagline: String,
    val category: ShowcaseCategory,
    val iconRes: Int,
    val accentColor: Color,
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
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 28.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

private val showcaseBackdrops = listOf("纯净画布", "流动光斑", "几何网格", "地图纹理")
private val panelEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

@Composable
private fun GlassComponentsApp(preferences: SharedPreferences) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0=组件库, 1=体验馆, 2=外观
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }

    var dark by rememberSaveable { mutableStateOf(preferences.getBoolean("dark", false)) }
    var backdropIndex by rememberSaveable { mutableIntStateOf(preferences.getInt("backdrop_v2", 0).coerceIn(showcaseBackdrops.indices)) }
    var transparency by rememberSaveable { mutableFloatStateOf(preferences.getFloat("glass_transparency", 0.65f).coerceIn(0f, 1f)) }
    var customTransparency by rememberSaveable { mutableStateOf(preferences.getBoolean("glass_custom_transparency", false)) }
    var fontScale by rememberSaveable { mutableFloatStateOf(preferences.getFloat("font", 1f).coerceIn(0.85f, 1.5f)) }

    var showTransparencyBar by rememberSaveable { mutableStateOf(false) }
    var showDetailOptions by rememberSaveable { mutableStateOf(false) }

    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastJob by remember { mutableStateOf<Job?>(null) }

    val report: (String) -> Unit = { message ->
        toastJob?.cancel()
        toastMessage = message
        toastJob = scope.launch {
            delay(1850L)
            toastMessage = null
        }
    }

    fun setDarkMode(next: Boolean) {
        dark = next
        preferences.edit().putBoolean("dark", next).apply()
    }

    fun setBackdrop(next: Int) {
        backdropIndex = next.coerceIn(showcaseBackdrops.indices)
        preferences.edit().putInt("backdrop_v2", backdropIndex).apply()
    }

    fun setCustomTransparency(value: Float) {
        transparency = value.coerceIn(0f, 1f)
        customTransparency = true
        preferences.edit()
            .putFloat("glass_transparency", transparency)
            .putBoolean("glass_custom_transparency", true)
            .apply()
    }

    fun resetCustomTransparency() {
        customTransparency = false
        transparency = 0.65f
        preferences.edit()
            .putBoolean("glass_custom_transparency", false)
            .putFloat("glass_transparency", 0.65f)
            .apply()
    }

    fun setAppFontScale(next: Float) {
        fontScale = next.coerceIn(0.85f, 1.5f)
        preferences.edit().putFloat("font", fontScale).apply()
    }

    // Keep system status/nav bar icons legible over light/dark backdrops (including Android 8.0 API 26 nav bar scrim)
    SideEffect {
        val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            window.navigationBarColor = if (!dark) {
                android.graphics.Color.argb(0x55, 0, 0, 0)
            } else {
                android.graphics.Color.TRANSPARENT
            }
        }
    }

    val selected = labLiquidGlassSamples.firstOrNull { it.id == selectedId }

    fun goBack() {
        if (showTransparencyBar) {
            showTransparencyBar = false
        } else if (showDetailOptions) {
            showDetailOptions = false
        } else if (selectedId != null) {
            selectedId = null
        } else if (activeTab != 0) {
            activeTab = 0
        }
    }

    BackHandler(selected != null || activeTab != 0 || showTransparencyBar || showDetailOptions) { goBack() }

    val baseDensity = LocalDensity.current
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale)) {
            ProvideGlassTheme(
                dark = dark,
                transparency = transparency,
                customTransparency = customTransparency,
            ) {
                GlassBackdropBox(
                    modifier = Modifier.fillMaxSize(),
                    background = { ShowcaseBackdropScene(backdropIndex, glassIsDark) },
                    overlays = {
                        Box(Modifier.fillMaxSize()) {
                            if (selected == null) {
                                // Main toC shell: Top bar + Content + Floating Bottom Glass Tabs
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .statusBarsPadding(),
                                ) {
                                    HomeTopHeader(
                                        activeTab = activeTab,
                                        dark = dark,
                                        backdropIndex = backdropIndex,
                                        transparency = transparency,
                                        customTransparency = customTransparency,
                                        onToggleDark = {
                                            setDarkMode(!dark)
                                            report(if (dark) "已切换深色外观" else "已切换浅色外观")
                                        },
                                        onToggleTransparencyBar = { showTransparencyBar = !showTransparencyBar },
                                        onCycleBackdrop = {
                                            val next = (backdropIndex + 1) % showcaseBackdrops.size
                                            setBackdrop(next)
                                            report("背景：${showcaseBackdrops[next]}")
                                        },
                                        onResetTransparency = {
                                            resetCustomTransparency()
                                            report("已恢复默认透明度")
                                        },
                                    )

                                    AnimatedVisibility(
                                        visible = showTransparencyBar,
                                        enter = fadeIn(tween(180)) + expandVertically(tween(240, easing = panelEasing)),
                                        exit = fadeOut(tween(140)) + shrinkVertically(tween(200, easing = panelEasing)),
                                    ) {
                                        QuickTransparencyCard(
                                            transparency = transparency,
                                            customTransparency = customTransparency,
                                            onTransparencyChange = ::setCustomTransparency,
                                            onReset = {
                                                resetCustomTransparency()
                                                report("已恢复默认透明度")
                                            },
                                            onClose = { showTransparencyBar = false },
                                        )
                                    }

                                    Box(Modifier.weight(1f).fillMaxWidth()) {
                                        when (activeTab) {
                                            0 -> GalleryHomeScreen(
                                                query = query,
                                                onQueryChange = { query = it },
                                                categoryIndex = categoryIndex,
                                                onCategoryChange = { categoryIndex = it },
                                                bottomInset = 98.dp,
                                                onOpenSample = { sample ->
                                                    selectedId = sample.id
                                                    showDetailOptions = false
                                                },
                                            )
                                            1 -> GlassPlaygroundScreen(
                                                bottomInset = 98.dp,
                                                report = report,
                                            )
                                            else -> GlassAppearanceStudioScreen(
                                                dark = dark,
                                                onDarkChange = ::setDarkMode,
                                                backdropIndex = backdropIndex,
                                                onBackdropChange = ::setBackdrop,
                                                transparency = transparency,
                                                customTransparency = customTransparency,
                                                onTransparencyChange = ::setCustomTransparency,
                                                onResetTransparency = ::resetCustomTransparency,
                                                fontScale = fontScale,
                                                onFontScaleChange = ::setAppFontScale,
                                                bottomInset = 98.dp,
                                                report = report,
                                            )
                                        }
                                    }
                                }

                                // Floating Liquid Glass Bottom Dock
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    ExactLiquidGlassTabs(
                                        options = listOf(
                                            ExactGlassTabOption("组件库", R.drawable.settings_display),
                                            ExactGlassTabOption("体验馆", R.drawable.chat_play),
                                            ExactGlassTabOption("外观", if (dark) R.drawable.v12_theme_moon else R.drawable.v12_theme_sun),
                                        ),
                                        selectedIndex = activeTab,
                                        onSelect = { activeTab = it },
                                        size = ExactGlassTabsSize.LG,
                                    )
                                }
                            } else {
                                // Polished Component Detail Page
                                key(selected.id) {
                                    val draftKey = "draft.${selected.id}"
                                    var draft by remember {
                                        mutableStateOf(readLabDraft(preferences.getString(draftKey, null), selected))
                                    }
                                    var resetCount by remember { mutableIntStateOf(0) }
                                    fun updateDraft(next: LabDraft) {
                                        draft = next
                                        preferences.edit().putString(draftKey, next.toJson().toString()).apply()
                                    }

                                    Column(
                                        Modifier
                                            .fillMaxSize()
                                            .statusBarsPadding(),
                                    ) {
                                        DetailTopBar(
                                            sample = selected,
                                            dark = dark,
                                            backdropName = showcaseBackdrops[backdropIndex],
                                            hasOptions = selected.states.size > 1 || selected.editableText || selected.adjustable,
                                            showTransparencyBar = showTransparencyBar,
                                            showDetailOptions = showDetailOptions,
                                            onBack = {
                                                selectedId = null
                                                showDetailOptions = false
                                            },
                                            onToggleDark = {
                                                setDarkMode(!dark)
                                                report(if (dark) "已切换深色外观" else "已切换浅色外观")
                                            },
                                            onToggleTransparency = { showTransparencyBar = !showTransparencyBar },
                                            onToggleOptions = { showDetailOptions = !showDetailOptions },
                                            onCycleBackdrop = {
                                                val next = (backdropIndex + 1) % showcaseBackdrops.size
                                                setBackdrop(next)
                                                report("背景：${showcaseBackdrops[next]}")
                                            },
                                            onReset = {
                                                preferences.edit().remove(draftKey).apply()
                                                draft = selected.initial
                                                resetCount++
                                                report("已重置当前演示")
                                            },
                                        )

                                        AnimatedVisibility(
                                            visible = showTransparencyBar,
                                            enter = fadeIn(tween(180)) + expandVertically(tween(240, easing = panelEasing)),
                                            exit = fadeOut(tween(140)) + shrinkVertically(tween(200, easing = panelEasing)),
                                        ) {
                                            QuickTransparencyCard(
                                                transparency = transparency,
                                                customTransparency = customTransparency,
                                                onTransparencyChange = ::setCustomTransparency,
                                                onReset = {
                                                    resetCustomTransparency()
                                                    report("已恢复默认透明度")
                                                },
                                                onClose = { showTransparencyBar = false },
                                            )
                                        }

                                        AnimatedVisibility(
                                            visible = showDetailOptions,
                                            enter = fadeIn(tween(180)) + expandVertically(tween(240, easing = panelEasing)),
                                            exit = fadeOut(tween(140)) + shrinkVertically(tween(200, easing = panelEasing)),
                                        ) {
                                            DetailOptionsGlassCard(
                                                sample = selected,
                                                draft = draft,
                                                onDraftChange = ::updateDraft,
                                                onClose = { showDetailOptions = false },
                                            )
                                        }

                                        Box(Modifier.weight(1f).fillMaxWidth()) {
                                            key(resetCount) { selected.draw(draft, report) }
                                        }
                                    }
                                }
                            }

                            // Floating Liquid Glass Pill Toast
                            AnimatedVisibility(
                                visible = toastMessage != null,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .statusBarsPadding()
                                    .padding(top = 64.dp, start = 24.dp, end = 24.dp),
                                enter = fadeIn(tween(180)) + slideInVertically(tween(240, easing = panelEasing)) { -it / 2 },
                                exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 2 },
                            ) {
                                val msg = toastMessage.orEmpty()
                                ExactLiquidGlassCard(
                                    cornerRadius = 999.dp,
                                    blur = 4.dp,
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = msg,
                                        color = GlassInk,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun HomeTopHeader(
    activeTab: Int,
    dark: Boolean,
    backdropIndex: Int,
    transparency: Float,
    customTransparency: Boolean,
    onToggleDark: () -> Unit,
    onToggleTransparencyBar: () -> Unit,
    onCycleBackdrop: () -> Unit,
    onResetTransparency: () -> Unit,
) {
    val heading = when (activeTab) {
        0 -> "Liquid Glass"
        1 -> "沉浸体验馆"
        else -> "外观与透明度"
    }
    val subtitle = when {
        customTransparency -> "自定义通透度 ${(transparency * 100).roundToInt()}% · ${showcaseBackdrops[backdropIndex]}"
        activeTab == 0 -> "${labLiquidGlassSamples.size} 个光学折射组件 · Android Compose"
        activeTab == 1 -> "全部组件协同交互示范"
        else -> "实时调节玻璃透明度、外观与背景"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = heading,
                color = GlassInk,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = GlassMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        ExactLiquidGlassButtonGroupRow {
            ExactLiquidGlassButtonGroup(
                size = ExactGlassButtonGroupSize.MD,
                material = LiquidGlassMaterial.CLEAR,
                tint = 0f,
            ) {
                ExactLiquidGlassButtonGroupItem(
                    onClick = onToggleDark,
                    iconRes = if (dark) R.drawable.v12_theme_sun else R.drawable.v12_theme_moon,
                    contentDescriptionText = if (dark) "切换浅色" else "切换深色",
                )
            }
            ExactLiquidGlassMenuButtonGroup(
                iconRes = R.drawable.call_more,
                contentDescriptionText = "更多菜单",
                size = ExactGlassButtonGroupSize.MD,
                material = LiquidGlassMaterial.CLEAR,
                tint = 0f,
                entries = buildList {
                    add(ExactGlassMenuEntry("调节组件透明度", R.drawable.settings_display) { onToggleTransparencyBar() })
                    add(ExactGlassMenuEntry("切换背景 · ${showcaseBackdrops[backdropIndex]}", R.drawable.lg_archive) { onCycleBackdrop() })
                    add(
                        ExactGlassMenuEntry(
                            if (dark) "切换浅色外观" else "切换深色外观",
                            if (dark) R.drawable.v12_theme_sun else R.drawable.v12_theme_moon,
                        ) { onToggleDark() },
                    )
                    if (customTransparency) {
                        add(
                            ExactGlassMenuEntry("恢复默认透明度", R.drawable.ui_refresh, separatorBefore = true) {
                                onResetTransparency()
                            },
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun DetailTopBar(
    sample: LabSample,
    dark: Boolean,
    backdropName: String,
    hasOptions: Boolean,
    showTransparencyBar: Boolean,
    showDetailOptions: Boolean,
    onBack: () -> Unit,
    onToggleDark: () -> Unit,
    onToggleTransparency: () -> Unit,
    onToggleOptions: () -> Unit,
    onCycleBackdrop: () -> Unit,
    onReset: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExactLiquidGlassButtonGroup(
            size = ExactGlassButtonGroupSize.MD,
            material = LiquidGlassMaterial.CLEAR,
            tint = 0f,
        ) {
            ExactLiquidGlassButtonGroupItem(
                onClick = onBack,
                iconRes = R.drawable.ui_back,
                reveal = "返回",
            )
        }

        Column(Modifier.weight(1f)) {
            Text(
                text = sample.shortTitle,
                color = GlassInk,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = sample.englishName,
                color = GlassMuted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        ExactLiquidGlassButtonGroupRow {
            ExactLiquidGlassButtonGroup(
                size = ExactGlassButtonGroupSize.MD,
                material = LiquidGlassMaterial.CLEAR,
                tint = 0f,
            ) {
                ExactLiquidGlassButtonGroupItem(
                    onClick = onToggleDark,
                    iconRes = if (dark) R.drawable.v12_theme_sun else R.drawable.v12_theme_moon,
                    contentDescriptionText = if (dark) "切换浅色" else "切换深色",
                )
            }
            ExactLiquidGlassMenuButtonGroup(
                iconRes = R.drawable.call_more,
                contentDescriptionText = "演示选项",
                size = ExactGlassButtonGroupSize.MD,
                material = LiquidGlassMaterial.CLEAR,
                tint = 0f,
                entries = buildList {
                    add(
                        ExactGlassMenuEntry(
                            if (showTransparencyBar) "收起透明度调节" else "调节组件透明度",
                            R.drawable.settings_display,
                        ) { onToggleTransparency() },
                    )
                    if (hasOptions) {
                        add(
                            ExactGlassMenuEntry(
                                if (showDetailOptions) "收起组件选项" else "组件状态与选项",
                                R.drawable.ui_menu,
                            ) { onToggleOptions() },
                        )
                    }
                    add(ExactGlassMenuEntry("切换背景 · $backdropName", R.drawable.lg_archive) { onCycleBackdrop() })
                    add(ExactGlassMenuEntry("重置当前演示", R.drawable.ui_refresh, separatorBefore = true) { onReset() })
                },
            )
        }
    }
}

@Composable
private fun QuickTransparencyCard(
    transparency: Float,
    customTransparency: Boolean,
    onTransparencyChange: (Float) -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    val dark = glassIsDark
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        ExactLiquidGlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (customTransparency) "组件透明度 · ${(transparency * 100).roundToInt()}%" else "组件透明度 · 默认光学",
                        color = GlassInk,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("左右拖动实时调整所有玻璃通透度", color = GlassMuted, fontSize = 11.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (customTransparency) {
                        ExactLiquidGlassButton(
                            onClick = onReset,
                            size = ExactGlassButtonSize.SM,
                            label = "默认",
                        )
                    }
                    ExactLiquidGlassButton(
                        onClick = onClose,
                        size = ExactGlassButtonSize.SM,
                        iconRes = R.drawable.ui_close,
                        contentDescriptionText = "关闭透明度调节",
                    )
                }
            }
            ExactLiquidGlassSlider(
                value = transparency,
                onValueChange = onTransparencyChange,
                accent = if (dark) Color(0xff0a84ff) else Color(0xff007aff),
            )
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("浓磨砂", color = GlassMuted, fontSize = 10.5.sp)
                Text("纯水晶", color = GlassMuted, fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
private fun DetailOptionsGlassCard(
    sample: LabSample,
    draft: LabDraft,
    onDraftChange: (LabDraft) -> Unit,
    onClose: () -> Unit,
) {
    val dark = glassIsDark
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        ExactLiquidGlassCard(cornerRadius = 22.dp, contentPadding = PaddingValues(14.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("组件演示选项", color = GlassInk, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                ExactLiquidGlassButton(
                    onClick = onClose,
                    size = ExactGlassButtonSize.SM,
                    iconRes = R.drawable.ui_close,
                    contentDescriptionText = "收起选项",
                )
            }
            if (sample.states.size > 1) {
                Spacer(Modifier.height(10.dp))
                ExactLiquidGlassTabs(
                    options = sample.states.map { ExactGlassTabOption(it) },
                    selectedIndex = draft.state,
                    onSelect = { onDraftChange(draft.copy(state = it)) },
                    size = ExactGlassTabsSize.SM,
                )
            }
            if (sample.editableText) {
                Spacer(Modifier.height(10.dp))
                ExactLiquidGlassInput(
                    value = draft.text,
                    onValueChange = { onDraftChange(draft.copy(text = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "自定义样例文案",
                    size = ExactGlassInputSize.SM,
                    clearable = true,
                )
            }
            if (sample.adjustable) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("局部参数 / 遮罩", color = GlassMuted, fontSize = 11.5.sp)
                    Text("${(draft.amount * 100).roundToInt()}%", color = GlassInk, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
                ExactLiquidGlassSlider(
                    value = draft.amount,
                    onValueChange = { onDraftChange(draft.copy(amount = it)) },
                    accent = if (dark) Color(0xff0a84ff) else Color(0xff007aff),
                )
            }
        }
    }
}

@Composable
private fun GalleryHomeScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    categoryIndex: Int,
    onCategoryChange: (Int) -> Unit,
    bottomInset: androidx.compose.ui.unit.Dp,
    onOpenSample: (LabSample) -> Unit,
) {
    val categories = ShowcaseCategory.entries
    val selectedCategory = categories[categoryIndex.coerceIn(categories.indices)]
    val matches = remember(query, selectedCategory) {
        val needle = query.trim()
        labLiquidGlassSamples.filter { sample ->
            val catOk = selectedCategory == ShowcaseCategory.ALL || sample.category == selectedCategory
            val qOk = needle.isEmpty() ||
                sample.shortTitle.contains(needle, ignoreCase = true) ||
                sample.englishName.contains(needle, ignoreCase = true) ||
                sample.tagline.contains(needle, ignoreCase = true)
            catOk && qOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = bottomInset),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Real Liquid Glass Search Input with AGSL clear droplet!
        ExactLiquidGlassInput(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = "搜索组件，如 Button / Input / Switch",
            size = ExactGlassInputSize.MD,
            clearable = true,
            start = {
                Image(
                    painter = painterResource(R.drawable.ui_search),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(GlassInk),
                )
            },
        )

        // Real Liquid Glass Category Tabs with traveling refracting lens!
        ExactLiquidGlassTabs(
            options = categories.map { ExactGlassTabOption(it.label) },
            selectedIndex = categoryIndex,
            onSelect = onCategoryChange,
            size = ExactGlassTabsSize.SM,
        )

        // Responsive 2-column (or 1-column on narrow screens) Glass Card gallery
        if (matches.isEmpty()) {
            ExactLiquidGlassCard(cornerRadius = 24.dp, contentPadding = PaddingValues(24.dp)) {
                Text("未找到匹配的组件", color = GlassInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("试试清空搜索词或切换到「全部」分类", color = GlassMuted, fontSize = 12.5.sp)
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 320.dp) 2 else 1
                val rows = matches.chunked(columns)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { rowItems ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowItems.forEach { sample ->
                                ComponentGalleryTile(
                                    sample = sample,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onOpenSample(sample) },
                                )
                            }
                            if (rowItems.size < columns) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComponentGalleryTile(
    sample: LabSample,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val dark = glassIsDark
    val tileAccent = if (dark && sample.accentColor.luminance() < 0.15f) Color(0xffe5e7eb) else sample.accentColor
    val vibrate = rememberGlassHaptic()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "gallery-tile-press",
    )

    ExactLiquidGlassCard(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    vibrate()
                    onClick()
                },
            ),
        cornerRadius = 24.dp,
        blur = 3.dp,
        contentPadding = PaddingValues(15.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tileAccent.copy(alpha = if (dark) 0.22f else 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(sample.iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    colorFilter = ColorFilter.tint(tileAccent),
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(GlassInk.copy(alpha = if (dark) 0.10f else 0.06f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = sample.category.label,
                    color = GlassMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = sample.shortTitle,
            color = GlassInk,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = sample.englishName,
            color = tileAccent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = sample.tagline,
            color = GlassMuted,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShowcaseBackdropScene(backdropIndex: Int, dark: Boolean) {
    val base = GlassCanvas
    if (backdropIndex == 0) {
        Box(Modifier.fillMaxSize().background(base))
        return
    }
    Canvas(Modifier.fillMaxSize().background(base)) {
        val w = size.width
        val h = size.height
        when (backdropIndex) {
            1 -> {
                drawCircle(
                    Brush.radialGradient(
                        0f to (if (dark) Color(0x703b82f6) else Color(0x5c3b82f6)),
                        0.65f to (if (dark) Color(0x286366f1) else Color(0x2460a5fa)),
                        1f to Color.Transparent,
                        center = Offset(w * 0.16f, h * 0.14f),
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.16f, h * 0.14f),
                )
                drawCircle(
                    Brush.radialGradient(
                        0f to (if (dark) Color(0x66ec4899) else Color(0x4ef472b6)),
                        0.6f to (if (dark) Color(0x24f97316) else Color(0x22fb923c)),
                        1f to Color.Transparent,
                        center = Offset(w * 0.88f, h * 0.30f),
                        radius = w * 0.66f,
                    ),
                    radius = w * 0.66f,
                    center = Offset(w * 0.88f, h * 0.30f),
                )
                drawCircle(
                    Brush.radialGradient(
                        0f to (if (dark) Color(0x6210b981) else Color(0x4a14b8a6)),
                        0.65f to (if (dark) Color(0x2406b6d4) else Color(0x2038bdf8)),
                        1f to Color.Transparent,
                        center = Offset(w * 0.24f, h * 0.74f),
                        radius = w * 0.76f,
                    ),
                    radius = w * 0.76f,
                    center = Offset(w * 0.24f, h * 0.74f),
                )
                drawCircle(
                    Brush.radialGradient(
                        0f to (if (dark) Color(0x52f59e0b) else Color(0x42fbbf24)),
                        1f to Color.Transparent,
                        center = Offset(w * 0.84f, h * 0.86f),
                        radius = w * 0.58f,
                    ),
                    radius = w * 0.58f,
                    center = Offset(w * 0.84f, h * 0.86f),
                )
                val lineCol = if (dark) Color.White.copy(alpha = 0.06f) else Color(0xff1e293b).copy(alpha = 0.055f)
                val step = 40.dp.toPx()
                var y = step
                while (y < h) {
                    drawLine(lineCol, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                    y += step
                }
            }
            2 -> {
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
            3 -> {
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
