package com.glasscomponents.android.glass

import org.junit.Assert.*
import org.junit.Test

class GlassActionsTest {
    @Test fun finalPointerPositionDoesNotDependOnNumberOfMoves() {
        assertEquals(0f, slidePosition(40f, 56f, 432f), 0f)
        assertFalse(confirmSlide(slidePosition(220f,56f,432f), .9f, true))
        assertTrue(confirmSlide(slidePosition(460f,56f,432f), .9f, true))
        assertEquals(1f, slidePosition(548f,56f,432f), 0f)
    }

    @Test fun flickNeedsForwardSpeedAndAtLeastHalfTravel() {
        assertFalse(confirmSlide(.49f, .9f, true, 900f))
        assertFalse(confirmSlide(.51f, .9f, false, 900f))
        assertFalse(confirmSlide(.85f, .9f, true, -900f))
        assertTrue(confirmSlide(.5f, .9f, true, 600f))
    }

    @Test fun slideRequiresReleaseOrEnd() {
        assertFalse(confirmSlide(.899f,.9f,true))
        assertFalse(confirmSlide(.95f,.9f,false))
        assertTrue(confirmSlide(.9f,.9f,true))
        assertTrue(confirmSlide(1f,.9f,false))
    }

    @Test fun blocksReentryAndAllowsRetryOnlyOnError() {
        val state = GlassActionState()
        assertTrue(state.begin())
        assertFalse(state.begin())
        state.complete(false)
        assertTrue(state.begin())
        state.complete(true)
        state.complete(false)
        assertFalse(state.begin())
        assertEquals(GlassActionPhase.Success, state.phase)
    }

    @Test fun ranksMatchesAndFoldsAccents() {
        val items = listOf(GlassSearchResult("A", "cafe"), GlassSearchResult("Decafe"),
            GlassSearchResult("My Cafe"), GlassSearchResult("Café"), GlassSearchResult("Other"))
        assertEquals(items.take(4).reversed(), rankGlassResults(items, " CAFÉ "))
        assertTrue(rankGlassResults(items, "其它").isEmpty())
    }
}
