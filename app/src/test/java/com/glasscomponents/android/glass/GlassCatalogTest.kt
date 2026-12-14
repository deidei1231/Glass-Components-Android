package com.glasscomponents.android.glass

import com.glasscomponents.android.demo.labLiquidGlassSamples
import org.junit.Assert.*
import org.junit.Test

class GlassCatalogTest {
    @Test fun everyReferenceComponentHasItsOwnGalleryEntry() {
        val catalog = labLiquidGlassSamples
        val expected = setOf("GlassButton", "ButtonGroup", "GlassInput", "GlassTabs", "GlassCard",
            "RangeSlider", "GlassSwitch", "DateReel", "Select", "Dropdown Menu", "Popover", "Menu",
            "Action Button", "Slide to Confirm", "Search", "Checkbox", "Badge", "Accordion", "Dialog", "Toast", "Sweep", "Drawer", "Message")
        assertEquals(expected, catalog.map { it.englishName }.toSet())
        assertEquals(expected.size, catalog.size)
        assertEquals(catalog.size, catalog.distinctBy { it.id }.size)
        for (sample in catalog) {
            assertTrue(sample.id, sample.initial.state in sample.states.indices)
            assertTrue(sample.id, sample.sources.isNotEmpty() && sample.entries.isNotEmpty())
        }
    }
}
