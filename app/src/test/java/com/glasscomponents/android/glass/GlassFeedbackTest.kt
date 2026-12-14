package com.glasscomponents.android.glass

import org.junit.Assert.*
import org.junit.Test

class GlassFeedbackTest {
    @Test fun toastUpdatesInPlaceDoesNotResurrectAndInvokesOnce() {
        val state = GlassToastState()
        var undone = 0
        val first = state.show("loading", 0)
        val second = state.show("archived", 2000, "undo") { undone++ }
        state.toggle()
        assertTrue(state.expanded)
        state.update(first, "done")
        assertEquals(listOf("archived","done"), state.messages.map { it.message })
        state.dismiss(second, true)
        state.dismiss(second, true)
        assertEquals(1, undone)
        assertFalse(state.expanded)
        state.dismiss(first)
        state.update(first, "late")
        assertTrue(state.messages.isEmpty())
    }

    @Test fun capsStackAndKeepsMostRecent() {
        val state = GlassToastState()
        repeat(8) { state.show(it.toString()) }
        assertEquals(listOf("7","6","5","4","3","2"), state.messages.map { it.message })
    }

    @Test fun drawerUsesTravelAndReleaseDirection() {
        assertFalse(shouldCloseDrawer(32f, 0f, 100f))
        assertTrue(shouldCloseDrawer(33f, 0f, 100f))
        assertTrue(shouldCloseDrawer(2f, 1200f, 100f))
        assertFalse(shouldCloseDrawer(60f, -1200f, 100f))
    }

    @Test fun waveCoversFarthestCorner() {
        assertEquals(5f, waveDistance(SweepFrom.Center, 4f,6f,1f,2f), .001f)
        assertEquals(4f, waveDistance(SweepFrom.Left, 4f,6f,1f,2f), .001f)
        assertEquals(6f, waveDistance(SweepFrom.Bottom, 4f,6f,1f,2f), .001f)
    }
}
