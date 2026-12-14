package com.marcow.bible.core.designsystem.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.marcow.bible.core.designsystem.theme.appColors

/** Single-line or multi-line heading text whose clipped end fades like Flutter's TextOverflow.fade. */
@Suppress("LongParameterList")
@Composable
fun AppFadingEdgeText(
    text: String,
    color: Color,
    fontFamily: FontFamily,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    var overflowsWidth by remember { mutableStateOf(false) }
    val background = appColors.canvas
    val fadeWidth = with(LocalDensity.current) { FadeWidth.toPx() }
    BoxWithConstraints(
        modifier = modifier.drawWithContent {
            drawContent()
            if (overflowsWidth) {
                val startX = (size.width - fadeWidth).coerceAtLeast(0f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Transparent,
                        1f to background,
                        startX = startX,
                        endX = size.width,
                    ),
                    topLeft = Offset(startX, 0f),
                    size = Size(size.width - startX, size.height),
                )
            }
        },
    ) {
        val style = TextStyle(
            color = color,
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            lineBreak = LineBreak.Simple,
        )
        val widthPx = constraints.maxWidth
        val textMeasurer = rememberTextMeasurer()
        val brokenText = remember(text, widthPx, maxLines, style) {
            flutterStyleBreak(textMeasurer, text, style, widthPx, maxLines)
        }
        Text(
            text = brokenText,
            color = color,
            fontFamily = fontFamily,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = fontWeight,
            maxLines = maxLines,
            overflow = TextOverflow.Clip,
            onTextLayout = { overflowsWidth = it.didOverflowWidth },
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { this.text = AnnotatedString(text) },
        )
    }
}

/**
 * Flutter's last-resort word split, made explicit.
 *
 * Android's line breaker does not expose Flutter's exact fallback: `LineBreak.Simple` moves an
 * overlong word whole onto the next line and clips it there instead of splitting it. Zero-width
 * spaces are not a safe substitute because the fallback glyph can consume measurable width. Measure
 * the widest prefix that fits the first line, break there, and let the remainder take the second
 * line; a single-line heading is left untouched because Flutter cannot split it vertically either.
 */
private fun flutterStyleBreak(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    style: TextStyle,
    widthPx: Int,
    maxLines: Int,
): String {
    fun widthOf(value: String): Int = textMeasurer.measure(
        text = value,
        style = style,
        maxLines = 1,
        softWrap = false,
        constraints = Constraints(maxWidth = Constraints.Infinity),
    ).size.width

    val broken = if (maxLines >= 2 && widthPx > 0 && widthOf(text) > widthPx) {
        var best = 0
        for (index in 1 until text.length) {
            if (widthOf(text.substring(0, index)) <= widthPx) best = index else break
        }
        val first = text.substring(0, best).trimEnd()
        val second = text.substring(best).trimStart()
        if (best in 1 until text.length && first.isNotEmpty() && second.isNotEmpty()) {
            "$first\n$second"
        } else {
            null
        }
    } else {
        null
    }
    return broken ?: text
}

private val FadeWidth = 24.dp
