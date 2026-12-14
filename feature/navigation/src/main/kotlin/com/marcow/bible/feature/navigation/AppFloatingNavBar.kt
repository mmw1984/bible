package com.marcow.bible.feature.navigation

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.marcow.bible.core.designsystem.components.AppControlSurface
import com.marcow.bible.core.designsystem.components.AppGlyphView
import com.marcow.bible.core.designsystem.theme.AppColors
import com.marcow.bible.core.designsystem.theme.LocalAppBlurEnabled
import com.marcow.bible.core.designsystem.theme.appColors
import com.marcow.bible.core.model.NavBarStyle
import kotlin.math.abs

/**
 * The floating bottom pill, mirroring `AppNavBar` in `legacy/flutter/lib/app_navbar.dart:69`.
 *
 * The pill is a frosted surface whose fill follows [style] exactly as Flutter chose it — an opaque
 * `surfaceRaised` for the solid style and a translucent `surface` for the blur one — carrying a
 * white indicator that both a tap and a horizontal drag move, and whose labels and icons darken
 * continuously while a drag is in flight.
 *
 * Every measurement and every gesture-to-index decision is delegated to the pure functions in
 * [AppNavBar.kt]: those are the parts the Flutter tests assert on, and the parts worth testing
 * without a device.
 *
 * @param items the tabs to show, filtered by `navBarItems(showDevotion)`.
 * @param selectedIndex the selected tab. It is coerced into range, so a shrinking [items] list —
 *   which is what hiding Devotions does — can never point outside it.
 * @param onSelected the tab a tap or a released drag settled on. It is never called with the tab
 *   that was already selected, because the Flutter build returned early in both cases.
 */
@Composable
fun AppFloatingNavBar(
    items: List<AppNavBarItem>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: NavBarStyle = NavBarStyle.MATERIAL_BLUR,
) {
    if (items.isEmpty()) return
    val colors = appColors
    val shape = RoundedCornerShape(AppNavBarHeight / 2)
    // The style settles both halves of "blurred or solid", not just the tint. `AppControlSurface`
    // reads the blur from `LocalAppBlurEnabled` and the tint from `emphasized`, and passing only
    // `emphasized` left `MATERIAL` rendering a blurred, half-transparent pill — which is neither
    // Flutter style, and is a difference no test of this module could see because the geometry is
    // identical in all three cases.
    //
    // It is provided here rather than left to the host because the host's own value is a different
    // decision: `LocalAppBlurEnabled` is the user's "glass off" switch, which has to win when it is
    // off, and a host that had to coordinate the two would have to know this bar's style argument
    // before calling it. Flutter asked one question — `navbarStyle == materialBlur` — and this is
    // the same one, asked where the answer is available.
    CompositionLocalProvider(LocalAppBlurEnabled provides (style == NavBarStyle.MATERIAL_BLUR)) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            // The inset Flutter's shell applied with `Positioned(left: 16, right: 16)` lives here rather
            // than in the host, because it is what the pill is *measured* against: `kAppNavBarMaxWidth`
            // is compared against the inset box, not the window. A host that forgot to inset would let
            // the pill grow 32 dp wider than Flutter's on a screen narrower than the cap.
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppNavBarHorizontalInset),
                contentAlignment = Alignment.Center,
            ) {
                val pillWidth = navBarPillWidth(maxWidth, items.size)
                AppControlSurface(
                    modifier = Modifier
                        .width(pillWidth)
                        .height(AppNavBarHeight)
                        // `BoxShadow(black @ .28 dark / .08 light, blurRadius: 14, offset: (0, 4))`.
                        // Compose has no CSS box-shadow and its shadow offset tracks the elevation, so
                        // the elevation carries the 4 px offset and the tint carries the darkness.
                        .shadow(
                            elevation = PillShadowElevation,
                            shape = shape,
                            clip = false,
                            ambientColor = pillShadowColor(colors),
                            spotColor = pillShadowColor(colors),
                        ),
                    shape = shape,
                    // Flutter filled the solid pill with `surfaceRaised` and the blurred one with a
                    // translucent `surface`, which is exactly the pair `AppControlSurface` calls
                    // "emphasized" and its frosted default. Which of the two pairs is reached is decided
                    // above, by the same `style`; this only says which pair.
                    emphasized = style == NavBarStyle.MATERIAL,
                    // Flutter stroked the pill as a foreground decoration at a flat `.72` in both styles,
                    // because a background border would lose its inner half to the blur clip. Spelling
                    // the alpha out keeps the solid style at `.72` too: `AppControlSurface` re-applies
                    // it when it blurs.
                    borderColor = colors.line.copy(alpha = PillStrokeAlpha),
                ) {
                    NavBarContent(
                        items = items,
                        pillWidth = pillWidth,
                        selectedIndex = selectedIndex,
                        onSelected = onSelected,
                    )
                }
            }
        }
    }
}

/**
 * The body of the pill: the draggable indicator underneath, the tabs on top of it.
 *
 * The indicator has two sources, because Flutter had the same two: while a drag is in flight it
 * tracks the finger with no animation at all, and the rest of the time it animates to the selected
 * tab. Deriving the animated value from [selectedIndex] rather than from the drag means a release
 * never has to wait for the host to echo the new index back before the pill starts moving.
 */
@Suppress("LoopWithTooManyJumpStatements")
@Composable
private fun NavBarContent(items: List<AppNavBarItem>, pillWidth: Dp, selectedIndex: Int, onSelected: (Int) -> Unit) {
    val density = LocalDensity.current
    // Hiding Devotions shortens the list without renaming a tab, so the host's index is coerced.
    val effectiveIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val itemWidth = navBarItemWidth(pillWidth, items.size)
    val itemWidthPx = with(density) { itemWidth.toPx() }

    val settled = animateFloatAsState(
        targetValue = effectiveIndex.toFloat(),
        animationSpec = tween(durationMillis = IndicatorAnimationMillis, easing = IndicatorEasing),
        label = "navBarIndicator",
    )
    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(effectiveIndex.toFloat()) }
    val indicatorPosition = if (dragging) dragPosition else settled.value
    // `BorderRadius.circular((kAppNavBarHeight - 8) / 2)` on Flutter's indicator container.
    val indicatorShape = RoundedCornerShape((AppNavBarHeight - IndicatorInset.dp * 2) / 2)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(AppNavBarHeight)
            // One gesture handler for the whole pill, exactly like Flutter's single `GestureDetector`
            // carrying both `onTapUp` and the `onHorizontalDrag*` callbacks.
            .pointerInput(items.size, effectiveIndex, itemWidthPx) {
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // The drag starts from wherever the indicator is *visually*, which is what
                    // `_dragStartOffset = widget.index` under a running animation produced.
                    val startPosition = settled.value
                    val startX = down.position.x
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            val target = if (moved) {
                                navBarIndexForRelease(dragPosition, items.size)
                            } else {
                                navBarIndexForTap(change.position.x, itemWidthPx, items.size)
                            }
                            dragging = false
                            if (target != effectiveIndex) onSelected(target)
                            break
                        }
                        if (!moved && abs(change.position.x - startX) > slop) {
                            moved = true
                            dragging = true
                            dragPosition = startPosition
                        }
                        if (moved) {
                            dragPosition = navBarOffsetForDrag(
                                startPosition = startPosition,
                                deltaX = change.position.x - startX,
                                itemWidth = itemWidthPx,
                                itemCount = items.size,
                            )
                            change.consume()
                        }
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                // `AnimatedPositioned` said `top: 4, bottom: 4`, so Flutter's pill floated a notch
                // below the bar's top edge. A `Box` aligns to the top start unless it is told
                // otherwise, and the width already spent `IndicatorInset` on both sides, so the
                // inset was being paid horizontally and not vertically.
                .align(Alignment.TopStart)
                .padding(
                    start = navBarIndicatorOffset(indicatorPosition, itemWidth.value).dp,
                    top = IndicatorInset.dp,
                )
                .width(itemWidth - IndicatorInset.dp * 2)
                .height(AppNavBarHeight - IndicatorInset.dp * 2)
                .shadow(
                    elevation = IndicatorShadowElevation,
                    shape = indicatorShape,
                    clip = false,
                    ambientColor = IndicatorShadowColor,
                    spotColor = IndicatorShadowColor,
                )
                // Flutter's indicator is a rounded pill (`BorderRadius.circular((58 - 8) / 2)`):
                // a bare `background` fill draws a square block instead.
                .clip(indicatorShape)
                .background(IndicatorFill, indicatorShape),
        )

        Row(
            modifier = Modifier
                .padding(horizontal = PillHorizontalPadding.dp)
                .fillMaxWidth()
                .height(AppNavBarHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                NavBarTab(
                    item = item,
                    modifier = Modifier.weight(1f),
                    selected = index == effectiveIndex,
                    effectiveSelectedness = if (dragging) {
                        navBarSelectedness(indicatorPosition, index)
                    } else if (index == effectiveIndex) {
                        1f
                    } else {
                        0f
                    },
                )
            }
        }
    }
}

/**
 * One tab: a glyph over its label, both darkening with [effectiveSelectedness].
 *
 * The tab carries no tap handler of its own — the pill handles the whole gesture — so it only
 * contributes the `Semantics(button: true, selected: …, label: …)` that Flutter put on it.
 */
@Composable
private fun NavBarTab(
    item: AppNavBarItem,
    effectiveSelectedness: Float,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = appColors
    val tint = navBarTabTint(muted = colors.muted, selectedness = effectiveSelectedness)
    Column(
        modifier = modifier
            .height(AppNavBarHeight)
            .semantics {
                this.selected = selected
                this.role = Role.Tab
                contentDescription = item.label
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppGlyphView(glyph = item.glyph, color = tint, size = 19.dp)
        Spacer(Modifier.height(3.dp))
        Text(
            text = item.label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = if (effectiveSelectedness > SelectednessThreshold) FontWeight.W600 else FontWeight.W500,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The pill's drop shadow, heavier in dark mode because the canvas is nearly black there. */
private fun pillShadowColor(colors: AppColors): Color = Color.Black.copy(
    alpha = if (colors.canvas.luminance() < DarkCanvasLuminance) PillShadowDarkAlpha else PillShadowLightAlpha,
)

/**
 * Where the two canvases split: `AppColors.Dark` paints `0xFF090909` and `AppColors.Light` paints
 * `0xFFF5F2EA`, so the dark canvas lands near black and the light one near white, and any threshold
 * between them separates them.
 */
private const val DarkCanvasLuminance = 0.5f

/** The indicator is a pure white fill in both themes, as it was in Flutter. */
private val IndicatorFill = Color.White

/** 240 ms `easeOutCubic`, the `AnimatedPositioned` duration when a drag is not in flight. */
private const val IndicatorAnimationMillis = 240

/** `effectiveSelectedness > .5` swapped the label weight, as in `_buildItem`. */
private const val SelectednessThreshold = 0.5f

/** The foreground stroke alpha Flutter pinned the pill to in both styles. */
private const val PillStrokeAlpha = 0.72f

private const val PillShadowLightAlpha = 0.08f
private const val PillShadowDarkAlpha = 0.28f

private val PillShadowElevation = 4.dp

/** The indicator's `blurRadius: 8, offset: (0, 2)`, as an elevation of the same offset. */
private val IndicatorShadowElevation = 2.dp
private val IndicatorShadowColor = Color.Black.copy(alpha = 0.08f)

/** `Curves.easeOutCubic`, the indicator's curve — Compose spells a named cubic out as control points. */
private val IndicatorEasing = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
