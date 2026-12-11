package com.glasscomponents.android.glass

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

/**
 * Live backdrop GraphicsLayer captured behind Liquid Glass surfaces across Android 8.0–17 (API 26–37):
 * - API 33+ (Android 13–17): feeds AGSL RuntimeShader refraction + chromatic dispersion + blur chain.
 * - API 31–32 (Android 12–12L): feeds GPU RenderEffect Gaussian blur + 2-zone optical bevel lens refraction.
 * - API 26–30 (Android 8–11): feeds live hardware GraphicsLayer 2-zone optical bevel lens refraction +
 *   vibrancy boost + multi-tap optical frost softening.
 */
class GlassBackdrop(val layer: GraphicsLayer) {
    val coordinates = mutableStateOf<LayoutCoordinates?>(null)
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop? {
    if (!LocalView.current.isHardwareAccelerated) {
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
    return this
        .onGloballyPositioned { backdrop.coordinates.value = it }
        .drawWithContent {
            backdrop.layer.record { this@drawWithContent.drawContent() }
            drawLayer(backdrop.layer)
        }
}
