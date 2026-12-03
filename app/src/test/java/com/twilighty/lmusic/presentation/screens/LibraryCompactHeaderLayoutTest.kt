package com.twilighty.lmusic.presentation.screens

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LibraryCompactHeaderLayoutTest {

    // Rough sizes at font scale 1.0: the pill with "Playlists", the "Library" h1, the sync chip.
    private val pill = 140f
    private val title = 100f
    private val chip = 84f

    // The same at font scale 1.3.
    private val pillLarge = 172f
    private val titleLarge = 130f
    private val chipLarge = 96f

    private fun layout(
        width: Float,
        syncChip: Boolean,
        pillWidth: Float = pill,
        titleWidth: Float = title,
        chipWidth: Float = chip
    ) = resolveLibraryCompactHeaderLayout(
        rowWidthDp = width,
        pillIdealWidthDp = pillWidth,
        libraryTitleWidthDp = titleWidth,
        syncChipWidthDp = if (syncChip) chipWidth else 0f
    )

    @Test
    fun `phone widths without the sync chip show the Library title and the full pill`() {
        // 360 - 28 padding - 52 gear = 280 for title and pill; 280 - 140 - 8 = 132 >= 100.
        listOf(360f, 393f, 412f).forEach { width ->
            val result = layout(width, syncChip = false)
            assertTrue(result.showLibraryTitle, "width $width")
            assertEquals(pill, result.pillMaxWidthDp, 0.01f, "width $width")
        }
    }

    @Test
    fun `phone widths with the sync chip drop the title and give the pill the room`() {
        // The chip takes 84 + 8: the title would get 40 / 73 / 92 dp, less than its 100 dp.
        val expectedPillArea = mapOf(360f to 188f, 393f to 221f, 412f to 240f)
        expectedPillArea.forEach { (width, pillArea) ->
            val result = layout(width, syncChip = true)
            assertFalse(result.showLibraryTitle, "width $width")
            assertEquals(pillArea, result.pillMaxWidthDp, 0.01f, "width $width")
            assertTrue(result.pillMaxWidthDp >= pill, "width $width")
        }
    }

    @Test
    fun `large font scale keeps the longest tab name in full`() {
        fun large(width: Float, syncChip: Boolean) =
            layout(width, syncChip, pillWidth = pillLarge, titleWidth = titleLarge, chipWidth = chipLarge)

        // 360 dp leaves 280 - 172 - 8 = 100 dp, short of the 130 dp title.
        val narrow = large(360f, syncChip = false)
        assertFalse(narrow.showLibraryTitle)
        assertEquals(280f, narrow.pillMaxWidthDp, 0.01f)
        assertTrue(large(393f, syncChip = false).showLibraryTitle)
        assertTrue(large(412f, syncChip = false).showLibraryTitle)

        listOf(360f, 393f, 412f).forEach { width ->
            val result = large(width, syncChip = true)
            assertFalse(result.showLibraryTitle, "width $width")
            assertTrue(result.pillMaxWidthDp >= pillLarge, "width $width got ${result.pillMaxWidthDp}")
        }
        // 360 - 80 - (96 + 8) = 176.
        assertEquals(176f, large(360f, syncChip = true).pillMaxWidthDp, 0.01f)
    }

    @Test
    fun `the Library title shows only when the pill also fits in full`() {
        // Exactly enough: 80 + 140 + 8 + 100 = 328.
        assertTrue(layout(328f, syncChip = false).showLibraryTitle)
        assertFalse(layout(327f, syncChip = false).showLibraryTitle)

        val wide = layout(600f, syncChip = true)
        assertTrue(wide.showLibraryTitle)
        assertEquals(pill, wide.pillMaxWidthDp, 0.01f)
    }

    @Test
    fun `a row too narrow for anything never reports a negative pill width`() {
        val result = layout(120f, syncChip = true)
        assertFalse(result.showLibraryTitle)
        assertEquals(0f, result.pillMaxWidthDp, 0.01f)
    }
}
