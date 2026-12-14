package com.marcow.bible.core.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredWidth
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
    BoxWithConstraints(modifier = modifier) {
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
        val parts = brokenText.split('\n', limit = 2)
        val explicitBreak = parts.size == 2
        val maxVisualWidth = parts.maxOf { measureVisualWidth(textMeasurer, it, style) }
        val explicitLineOverflow = explicitBreak && maxVisualWidth > widthPx + VisualOverflowTolerancePx
        val fading = overflowsWidth || explicitLineOverflow
        Box(
            modifier = Modifier.drawWithContent {
                drawContent()
                if (fading) {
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
            if (explicitBreak) {
                val density = LocalDensity.current
                Column(
                    modifier = Modifier.fillMaxWidth().clearAndSetSemantics { this.text = AnnotatedString(text) },
                ) {
                    Text(
                        text = parts[0],
                        color = color,
                        fontFamily = fontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = fontWeight,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                    )
                    val secondWidth = remember(parts[1], style) { measureWidth(textMeasurer, parts[1], style) }
                    Text(
                        text = parts[1],
                        color = color,
                        fontFamily = fontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = fontWeight,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.requiredWidth(with(density) { secondWidth.coerceAtMost(widthPx).toDp() }),
                    )
                }
            } else {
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
    }
}
private fun measureWidth(textMeasurer: androidx.compose.ui.text.TextMeasurer, text: String, style: TextStyle): Int =
    textMeasurer.measure(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
        constraints = Constraints(maxWidth = Constraints.Infinity),
    ).size.width

private fun measureVisualWidth(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    style: TextStyle,
): Float {
    val layout = textMeasurer.measure(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
        constraints = Constraints(maxWidth = Constraints.Infinity),
    )
    var right = 0f
    for (index in text.indices) {
        if (!text[index].isWhitespace()) {
            right = maxOf(right, layout.getBoundingBox(index).right)
        }
    }
    return right
}

private fun String.indexOfFirstBreakOrEnd(start: Int): Int {
    for (index in start until length) {
        if (this[index].isWhitespace()) return index
    }
    return length
}

/**
 * Flutter's line-break choice, made explicit.
 *
 * Android's line breaker does not expose Flutter's exact fallback: `LineBreak.Simple` moves an
 * overlong word whole onto the next line and clips it there instead of splitting it. Zero-width
 * spaces are not a safe substitute because the fallback glyph can consume measurable width. Break at
 * a word boundary when the overflowing word can fit a line by itself; otherwise measure the widest
 * prefix that fits and split the overlong word there. A single-line heading is left untouched
 * because Flutter cannot split it vertically either.
 */
private fun flutterStyleBreak(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    style: TextStyle,
    widthPx: Int,
    maxLines: Int,
): String {
    fun widthOf(value: String): Int = measureWidth(textMeasurer, value, style)

    val broken = if (maxLines >= 2 && widthPx > 0 && widthOf(text) > widthPx) {
        var best = 0
        for (index in 1 until text.length) {
            if (widthOf(text.substring(0, index)) <= widthPx) best = index else break
        }
        val lastBreakOpportunity = text.substring(0, best).indexOfLast { it.isWhitespace() }
        val wordStart = lastBreakOpportunity + 1
        val wordEnd = text.indexOfFirstBreakOrEnd(wordStart)
        val overflowingWord = text.substring(wordStart, wordEnd)
        val useWordWrap = lastBreakOpportunity >= 0 &&
            widthOf(overflowingWord) <= widthPx &&
            text.substring(0, lastBreakOpportunity).isNotBlank()
        val breakIndex = if (useWordWrap) lastBreakOpportunity else best
        val first = text.substring(0, breakIndex).trimEnd()
        val second = text.substring(breakIndex).trimStart()
        if (breakIndex in 1 until text.length && first.isNotEmpty() && second.isNotEmpty()) {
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

// Rasterised glyph bounds differ by a few pixels between Flutter and Android at fractional densities.
private const val VisualOverflowTolerancePx = 16
