@file:Suppress("MaxLineLength")

package com.marcow.bible.core.designsystem.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Lucide shapes Flutter drew directly, vendored on the same 24×24 grid rather than approximated in
 * the app's own `AppGlyph` painter.
 *
 * The bottom navigation names `sparkles` and `sunrise`, while the shell and chat settings buttons
 * use Lucide's `settings` gear. `AppGlyph` has no equivalents for the first two and its original
 * `SETTINGS` was the app's target-like control glyph rather than a gear, so these shapes are drawn
 * by `AppGlyphView` from the SVG path data itself.
 */
fun lucideGlyphVector(glyph: AppGlyph): ImageVector = ImageVector.Builder(
    name = glyph.name,
    defaultWidth = LUCIDE_GRID.dp,
    defaultHeight = LUCIDE_GRID.dp,
    viewportWidth = LUCIDE_GRID,
    viewportHeight = LUCIDE_GRID,
).apply {
    when (glyph) {
        AppGlyph.BOOK -> lucidePath(
            "M12 5v16",
            "M20.001 19A2 2 0 0 0 22 17V5a2 2 0 0 0-1.999-2L16 3.002A5 5 0 0 0 12 5a5 5 0 0 0-4-2H4a2 2 0 0 0-2 2v12a2 2 0 0 0 1.999 2H8a5 5 0 0 1 4 2 5 5 0 0 1 4-2z",
        )

        AppGlyph.SPARKLES -> lucidePath(
            "M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z",
            "M20 2v4",
            "M22 4h-4",
            // Lucide authors this as `<circle cx="4" cy="20" r="2"/>`; path data is the same circle.
            "M6 20a2 2 0 1 1-4 0 2 2 0 1 1 4 0",
        )

        AppGlyph.SUNRISE -> lucidePath(
            "M12 3v6",
            "M16 17a4 4 0 0 0-8 0",
            "m19.07 9.93-1.41 1.41",
            "M2 17h2",
            "M20 17h2",
            "M22 21H2",
            "m4.93 9.93 1.41 1.41",
            "m9 6 3-3 3 3",
        )

        AppGlyph.SAVE -> lucidePath(
            "M15.2 3a2 2 0 0 1 1.4.6l3.8 3.8a2 2 0 0 1 .6 1.4V19a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M17 21v-7a1 1 0 0 0-1-1H8a1 1 0 0 0-1 1v7",
            "M7 3v4a1 1 0 0 0 1 1h7",
        )

        AppGlyph.CLOUD -> lucidePath(
            "M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9Z",
        )

        AppGlyph.CLOUD_OFF -> lucidePath(
            "M2 2l20 20",
            "M5.782 5.782A7 7 0 0 0 9 19h8.5a4.5 4.5 0 0 0 1.307-.193",
            "M21.532 16.5A4.5 4.5 0 0 0 17.5 10h-1.79A7.008 7.008 0 0 0 10 5.07",
        )

        AppGlyph.SETTINGS -> lucidePath(
            "M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915",
            // `<circle cx="12" cy="12" r="3"/>`.
            "M15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0",
        )

        else -> error("${glyph.name} is not a Lucide glyph")
    }
}.build()

private fun ImageVector.Builder.lucidePath(vararg paths: String) {
    paths.forEach { pathData ->
        addPath(
            pathData = addPathNodes(pathData),
            fill = SolidColor(Color.Transparent),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = LUCIDE_STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}

private const val LUCIDE_GRID = 24f
private const val LUCIDE_STROKE_WIDTH = 2f
