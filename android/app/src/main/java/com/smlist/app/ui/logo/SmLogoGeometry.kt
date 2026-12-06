package com.smlist.app.ui.logo

/**
 * Exact SM "Tick M" geometry from design/logo/logo-geometry.json
 * and animation timings from docs/LOGO.md.
 */
object SmLogoGeometry {
    const val CANVAS_SIZE = 256f
    const val STACKED_VIEW_HEIGHT = 336f
    const val STROKE_WIDTH = 22f

    // Exact path strings from design/logo/logo-geometry.json
    const val PATH_S = "M 89.14 91.55 A 28.25 28.25 0 1 0 66 136.00 A 28.25 28.25 0 1 1 42.86 180.45"
    const val PATH_M = "M 134.5 192 L 134.5 80 L 166.5 164"
    const val PATH_TICK = "M 166.5 164 L 218.5 56"
    const val PATH_STEM = "M 218.5 56 L 218.5 192"

    val MARK_PATHS = listOf(PATH_S, PATH_M, PATH_TICK, PATH_STEM)

    val WORDMARK_PATHS = listOf(
        "M 0 -100 L 0 0 L 44 0",
        "M 68 -72 L 68 0 M 68 -96 L 68 -95.99",
        "M 122.74 -64.32 A 18.0 18.0 0 1 0 108.0 -36.0 A 18.0 18.0 0 1 1 93.26 -7.68",
        "M 150.0 -86 L 150.0 -14 A 14 14 0 0 0 164.0 0 L 172.0 0 M 136.0 -72 L 176.0 -72",
    )

    const val WORDMARK_TRANSLATE_X = 79.6f
    const val WORDMARK_BASELINE = 292.0f
    const val WORDMARK_SCALE = 0.55f
    const val WORDMARK_STROKE_WIDTH = 17f

    // Timings in milliseconds (docs/LOGO.md)
    const val S_START_MS = 0
    const val S_DURATION_MS = 520
    const val M_START_MS = 380
    const val M_DURATION_MS = 340
    const val TICK_START_MS = 720
    const val TICK_DURATION_MS = 180
    const val STEM_START_MS = 860
    const val STEM_DURATION_MS = 260

    const val POP_START_MS = 900
    const val POP_DURATION_MS = 380
    const val POP_PEAK_SCALE = 1.07f

    const val WORDMARK_START_MS = 1050
    const val WORDMARK_STROKE_DURATION_MS = 340
    const val WORDMARK_STAGGER_MS = 75

    const val FADE_OUT_START_MS = 2100
    const val FADE_OUT_DURATION_MS = 500
    const val TOTAL_DURATION_MS = FADE_OUT_START_MS + FADE_OUT_DURATION_MS

    const val REDUCED_MOTION_FADE_IN_MS = 200
    const val REDUCED_MOTION_HOLD_MS = 600
    const val REDUCED_MOTION_FADE_OUT_MS = 200

    /**
     * Splits a multi-contour SVG path (such as "i" or "t") into individual "M ..." contours
     * so PathMeasure can draw every contour independently.
     */
    fun splitContours(pathData: String): List<String> =
        pathData.trim()
            .split(Regex("(?=M\\s)"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
