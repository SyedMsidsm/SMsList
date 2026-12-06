package com.smlist.app

import com.smlist.app.ui.logo.SmLogoGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmLogoGeometryTest {
    @Test
    fun markHasFourExactStrokes() {
        assertEquals(4, SmLogoGeometry.MARK_PATHS.size)
        assertTrue(SmLogoGeometry.MARK_PATHS.all { it.startsWith("M ") })
    }

    @Test
    fun wordmarkMultiContourLettersSplitCleanly() {
        assertEquals(4, SmLogoGeometry.WORDMARK_PATHS.size)
        // L: 1 contour, i: 2 contours (stem + dot), s: 1 contour, t: 2 contours (stem + crossbar)
        assertEquals(listOf(1, 2, 1, 2), SmLogoGeometry.WORDMARK_PATHS.map {
            SmLogoGeometry.splitContours(it).size
        })
    }

    @Test
    fun openingAnimationFinishesWithinSpecBudget() {
        val lastWordmarkEnd = SmLogoGeometry.WORDMARK_START_MS +
            (SmLogoGeometry.WORDMARK_PATHS.size - 1) * SmLogoGeometry.WORDMARK_STAGGER_MS +
            SmLogoGeometry.WORDMARK_STROKE_DURATION_MS
        assertTrue("Wordmark must finish before fade-out starts", lastWordmarkEnd < SmLogoGeometry.FADE_OUT_START_MS)
        assertTrue("Opening animation must not block past 2.6 s", SmLogoGeometry.TOTAL_DURATION_MS <= 2600)
    }
}
