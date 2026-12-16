package com.marcow.bible.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcow.bible.core.designsystem.icons.AppGlyph
import com.marcow.bible.core.designsystem.theme.appColors

/**
 * The calm empty state used when a screen has nothing to show yet.
 *
 * It stays inside the app's minimal visual language — no illustration, no bright accent — but gives
 * the state a clear visual anchor instead of leaving one faint sentence floating in a large panel.
 */
@Composable
fun AppEmptyState(glyph: AppGlyph, title: String, body: String, modifier: Modifier = Modifier) {
    val colors = appColors
    Column(
        modifier = modifier.widthIn(max = 300.dp).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .background(colors.surfaceRaised.copy(alpha = 0.58f), CircleShape)
                .border(1.dp, colors.line.copy(alpha = 0.78f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AppGlyphView(glyph = glyph, color = colors.muted, size = 28.dp)
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            color = colors.ink,
            fontSize = 17.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.W600,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(7.dp))
        Text(
            text = body,
            color = colors.muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
        )
    }
}
