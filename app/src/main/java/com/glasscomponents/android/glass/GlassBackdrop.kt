package com.glasscomponents.android.glass

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView

/** Live backdrop GraphicsLayer captured behind Liquid Glass surfaces on API 33+. */
class GlassBackdrop(val layer: GraphicsLayer) {
    val coordinates = mutableStateOf<LayoutCoordinates?>(null)
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !LocalView.current.isHardwareAccelerated) {
        return null
    }
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

@Composable
fun GlassBackdropBox(
    modifier: Modifier = Modifier,
    background: @Composable BoxScope.() -> Unit,
    overlays: @Composable BoxScope.() -> Unit,
) {
    val backdrop = rememberGlassBackdrop()
    Box(modifier) {
        Box(Modifier.matchParentSize().glassBackdropSource(backdrop), content = background)
        CompositionLocalProvider(LocalGlassBackdrop provides backdrop) { overlays() }
    }
}

fun Modifier.glassBackdropSource(backdrop: GlassBackdrop?): Modifier {
    if (backdrop == null) return this
    return onGloballyPositioned { backdrop.coordinates.value = it }.drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }
}
