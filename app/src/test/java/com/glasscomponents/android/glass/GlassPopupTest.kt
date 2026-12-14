package com.glasscomponents.android.glass

import androidx.compose.ui.unit.*
import org.junit.Assert.*
import org.junit.Test

class GlassPopupTest {
    @Test fun stretchFlipsNearBottomAndClampsHorizontalEdges() {
        val area = IntSize(360, 480)
        val panel = IntSize(180, 140)
        assertEquals(IntOffset(180, 248), glassPanelPosition(IntRect(290,400,350,460), panel, area, 12, GlassOpening.Stretch))
        assertEquals(IntOffset(0, 72), glassPanelPosition(IntRect(0,0,60,60), panel, area, 12, GlassOpening.Stretch))
    }

    @Test fun directionAndTightBounds() {
        val anchor = IntRect(60,60,100,100)
        for (mode in GlassOpening.entries) {
            assertEquals(IntOffset.Zero, glassPanelPosition(anchor, IntSize(220,250), IntSize(160,160), 12, mode))
        }
        assertEquals(IntOffset(112,40), glassPanelPosition(anchor, IntSize(80,80), IntSize(360,360), 12, GlassOpening.Left))
    }
}
