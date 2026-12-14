package com.glasscomponents.android.glass

import org.junit.Assert.*
import org.junit.Test

class GlassControlsTest {
    @Test fun accordionNavigationStopsAtBounds() {
        assertNull(nextAccordionIndex(0, -1, 3))
        assertEquals(1, nextAccordionIndex(0, 1, 3))
        assertNull(nextAccordionIndex(2, 1, 3))
        assertNull(nextAccordionIndex(0, 1, 0))
    }
}
