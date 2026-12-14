package com.marcow.bible.core.designsystem.components

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.marcow.bible.core.designsystem.theme.appColors

/** Single-line or multi-line heading text whose clipped end fades like Flutter's TextOverflow.fade. */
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
    Box(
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
        Text(
            // Flutter's breaker may split an overlong word when that is the only way to fit it.
            // Android normally keeps the whole word on one line, turning the same narrow title into a
            // hard clip; zero-width spaces expose the same opportunities without changing visible text.
            text = remember(text) { breakableText(text) },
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

private val FadeWidth = 24.dp

private fun breakableText(text: String): String = buildString(text.length * 2) {
    for (character in text) {
        append(character)
        if (character in 'A'..'Z' || character in 'a'..'z' || character in '0'..'9') append('\u200B')
    }
}
