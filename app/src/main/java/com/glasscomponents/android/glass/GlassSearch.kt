package com.glasscomponents.android.glass

import androidx.compose.animation.core.*
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.draw.shadow
import com.glasscomponents.android.R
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
import androidx.compose.ui.unit.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.Normalizer

internal data class GlassSearchResult(val title: String, val keywords: String = "", val id: String = title)
internal data class GlassSearchSource(
    val name: String, val symbol: String,
    val items: List<GlassSearchResult> = emptyList(),
    val iconRes: Int? = null,
    val search: (suspend (String) -> List<GlassSearchResult>)? = null,
)

private fun visibleSearchSources(width: Dp, available: Int) =
    ((width - 112.dp) / 55.dp).toInt().coerceIn(0, minOf(3, available))

private val accents = Regex("\\p{M}+")
private fun String.foldSearch() = Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(accents, "")

internal fun rankGlassResults(items: List<GlassSearchResult>, query: String): List<GlassSearchResult> {
    val key = query.foldSearch()
    return items.mapNotNull { item ->
        val text = item.title.foldSearch()
        val rank = when {
            text.startsWith(key) -> 0
            " $key" in text -> 1
            key in text -> 2
            key in item.keywords.foldSearch() -> 3
            else -> return@mapNotNull null
        }
        rank to item
    }.sortedBy { it.first }.map { it.second }
}

@Composable
internal fun ExactLiquidGlassSearch(
    sources: List<GlassSearchSource>, onSelect: (GlassSearchResult) -> Unit,
    modifier: Modifier = Modifier, placeholder: String = "搜索", initialQuery: String = "",
) {
    val requester = remember { FocusRequester() }
    var query by remember { mutableStateOf(initialQuery) }
    var filter by remember(sources) { mutableStateOf<GlassSearchSource?>(null) }
    val key = query.trim()
    val active = if (filter == null) sources else listOfNotNull(filter)
    val results = remember(key, active) { mutableStateMapOf<GlassSearchSource, List<GlassSearchResult>>() }
    val failed = remember(key, active) { mutableStateListOf<GlassSearchSource>() }
    val focus = LocalFocusManager.current
    var index by remember(key, active) { mutableIntStateOf(0) }
    LaunchedEffect(key, active) {
        if (key.isEmpty()) return@LaunchedEffect
        active.forEach { source ->
            launch {
                try {
                    val lookup = source.search
                    results[source] = if (lookup == null) rankGlassResults(source.items, key)
                    else { delay(180); lookup(key) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) { failed.add(source) }
            }
        }
    }
    val all = active.flatMap { results[it].orEmpty() }
    fun pick(item: GlassSearchResult) {
        query = ""
        focus.clearFocus()
        onSelect(item)
    }
    val animate = glassAnimationsEnabled()
    val apart = key.isEmpty() && filter == null
    val gap by animateFloatAsState(if (apart) 1f else 0f,
        if (animate) spring(.76f, if (apart) 130f else 320f) else snap(), label = "search-drops")
    val ink = GlassInk
    val shell = RoundedCornerShape(22.dp)
    val surface = if (glassIsDark) Color(0xff25293a) else Color.White
    val expanded = key.isNotEmpty()
    val reveal by animateFloatAsState(if (expanded && gap < .15f) 1f else 0f,
        tween(if (animate) 125 else 0), label = "search-shell")
    Box(modifier.fillMaxWidth().imePadding()) {
        // Keep shadows outside the animated height clip while droplets separate.
        BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp)) {
            val count = visibleSearchSources(maxWidth, sources.size)
            val separation = gap.coerceIn(0f, 1f)
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                    shape = shell
                    shadowElevation = (1f - reveal) * 3.dp.toPx()
                })
                repeat(count) {
                    Box(Modifier.width(55.dp * separation).fillMaxHeight(), Alignment.CenterEnd) {
                        Box(Modifier.size(44.dp).graphicsLayer {
                            shape = shell
                            shadowElevation = separation * 3.dp.toPx()
                        })
                    }
                }
            }
        }
        Box(Modifier.matchParentSize().graphicsLayer { alpha = reveal }
            .shadow(5.dp, shell).background(surface.copy(alpha = .94f), shell)
            .border(1.dp, GlassMuted.copy(.18f), shell))
        Column(Modifier.fillMaxWidth().animateContentSize(tween(if (animate) 200 else 0))) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val count = visibleSearchSources(maxWidth, sources.size)
                val spacing = 55.dp * gap.coerceIn(0f,1f)
                val field = Modifier.fillMaxWidth().height(44.dp)
                Row(if (reveal >= 1f) field else field.glassDropSurface(gap, count, surface),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (filter == null) Image(painterResource(R.drawable.ui_search), null,
                            Modifier.padding(end = 8.dp).size(18.dp), colorFilter = ColorFilter.tint(GlassSecondary))
                        filter?.let { source ->
                            Text(source.name + " ×", Modifier.padding(end = 6.dp).clip(shell).background(Color(0x211684ff)).clickable { filter = null }.padding(8.dp, 4.dp),
                                color = Color(0xff1684ff), fontSize = 13.sp)
                        }
                        BasicTextField(query, { query = it }, Modifier.weight(1f).focusRequester(requester).onPreviewKeyEvent {
                            if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when {
                                it.key == Key.Escape -> if (query.isNotEmpty()) query = "" else filter = null
                                it.key == Key.Backspace && query.isEmpty() && filter != null -> filter = null
                                it.key == Key.DirectionDown && all.isNotEmpty() -> index = (index + 1) % all.size
                                it.key == Key.DirectionUp && all.isNotEmpty() -> index = (index - 1 + all.size) % all.size
                                it.key == Key.Tab && index in all.indices -> query = all[index].title
                                it.key == Key.Enter && index in all.indices -> pick(all[index])
                                else -> return@onPreviewKeyEvent false
                            }
                            true
                        }.semantics { contentDescription = placeholder },
                            singleLine = true, textStyle = TextStyle(ink, 15.sp), cursorBrush = SolidColor(ink),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { all.getOrNull(index)?.let { pick(it) } }),
                            decorationBox = { field ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isEmpty()) Text(placeholder, color = GlassMuted, maxLines = 1, fontSize = 14.sp)
                                    field()
                                }
                            })
                        if (query.isNotEmpty()) Text("×", Modifier.clickable { query = "" }
                            .semantics { contentDescription = "清空" }.padding(12.dp, 4.dp), color = GlassSecondary, fontSize = 20.sp)
                    }
                    sources.take(count).forEachIndexed { i, source ->
                        Box(Modifier.width(spacing).fillMaxHeight().graphicsLayer { alpha = ((gap - .25f - i * .12f) * 2f).coerceIn(0f, 1f) },
                            contentAlignment = Alignment.CenterEnd) {
                            if (gap > .01f) Box(Modifier.size(44.dp).clip(RoundedCornerShape(50))
                                .clickable(enabled = apart) { filter = source; requester.requestFocus() }.semantics { contentDescription = source.name },
                                Alignment.Center) {
                                if (source.iconRes != null) Image(painterResource(source.iconRes), null, Modifier.requiredSize(20.dp),
                                    colorFilter = ColorFilter.tint(ink))
                                else Text(source.symbol, color = ink, maxLines = 1)
                            }
                        }
                    }
                }
                if (apart && count < sources.size) {
                    Row(Modifier.padding(top = 52.dp).horizontalScroll(rememberScrollState())) {
                        sources.drop(count).forEach { source ->
                            ExactLiquidGlassButton({ filter = source; requester.requestFocus() }, label = source.name)
                        }
                    }
                }
            }
            if (expanded) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(GlassMuted.copy(.18f)))
                    val pending = active.size - results.size - failed.size
                    Text(if (pending > 0) "正在搜索…" else if (all.isEmpty()) "无匹配结果" else "${all.size} 个结果",
                        Modifier.padding(10.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = GlassMuted, fontSize = 12.sp)
                    active.forEach { source ->
                        val items = results[source].orEmpty()
                        if (source in failed) Text("${source.name} 暂时不可用", color = Color(0xffe85445))
                        if (items.isNotEmpty()) Text(source.name, Modifier.padding(10.dp, 4.dp), color = GlassSecondary, fontSize = 13.sp)
                        items.forEach { item ->
                            val highlighted = all.getOrNull(index) === item
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background(if (highlighted) Color(0x191684ff) else Color.Transparent)
                                .clickable { pick(item) }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                source.iconRes?.let { Image(painterResource(it), null, Modifier.size(18.dp),
                                    colorFilter = ColorFilter.tint(GlassSecondary)) }
                                Text(item.title, Modifier.weight(1f).padding(horizontal = 10.dp), color = ink, fontSize = 15.sp)
                                Image(painterResource(R.drawable.settings_arrow), null, Modifier.size(14.dp),
                                    colorFilter = ColorFilter.tint(GlassMuted))
                            }
                        }
                    }
                }
            }
        }
    }
}
