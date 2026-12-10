package com.curio.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import com.kyant.backdrop.backdrops.LayerBackdrop

/**
 * ── THE TEAR HEADER (v536) ────────────────────────────────────────────────
 *
 * A page's top area, rebuilt from nothing. The member, of the whole header
 * family: *"idk what i will say, like broo im asking for a complete overhaul for
 * the pages top area for the tear header instead of that a newly improved shared
 * header with beautifuly smooth morphing collapse and all, better edge to edge
 * and all. using the tear style like the buttom tear but not using the old design
 * or getting influcenced by it at all"*.
 *
 * So this shares no construction with the v532 scrim (which is deliberately left
 * in the tree untouched, so the two can be looked at side by side): no gradient
 * dissolving to nothing, no centred "condensing" label as the only motion, and no
 * assumption that the bar is a rectangle with an edge.
 *
 * ## The bar is a torn sheet of the page
 *
 * The header is the page's own hero colour, and its FOOT is a hand-torn fibre
 * edge ([CurioTearSurface]) that lies over the content with a very short shadow.
 * That is the app's bottom-tear gesture used at the top: the page is paper, and
 * the header is the strip that tore off it.
 *
 * ## The collapse is a morph, not a swap
 *
 * Three things move together on one [progress] value, all through `graphicsLayer`
 * (so a scroll frame is a rect, a path and two transforms — no re-measure, no
 * layout change, no second composition):
 *
 * 1. **Height.** A tall strip ([heroBody]) settles to the compact bar
 *    ([restingBody]) as the page scrolls under it.
 * 2. **The tear.** The fibre's depth goes from a rough ~9dp to a 0.7dp hairline —
 *    the header's identity flattens rather than disappearing.
 * 3. **The title.** One title, 1.14× and 10dp low at the start, settling to 1.0 on
 *    its baseline. It is not swapped for a smaller label; there is only ever one.
 *
 * The back door and the trailing actions are laid out once, in their final
 * positions, and simply become legible — a page whose hero has scrolled away must
 * never be without its way back, and nothing should "pop in" while the finger is
 * still moving.
 *
 * ## Edge to edge
 *
 * The sheet runs behind the status bar (the inset is applied to its CONTENT, not
 * to the surface), so there is no gap of page colour above the header and no
 * second surface starting below it. On a tablet the sheet still spans the window
 * while its controls sit in a centred band ([TearHeaderMaxWidth]).
 *
 * Call it as a SIBLING of the scrolling list (never inside the captured subtree)
 * and pass the list/grid state: the collapse comes from the shared
 * [heroFloatProgress] handoff, exactly as before, so a screen hands over one
 * object instead of plumbing a float.
 */

/** The header's content band on wide windows — the sheet spans the window,
 *  the controls stay readable and centred. */
private val TearHeaderMaxWidth: Dp = 820.dp

/** The tall form, before the page has scrolled. */
private val heroBody: Dp = 92.dp
private val heroBodyCompact: Dp = 74.dp

/** The settled bar. */
private val restingBody: Dp = 56.dp
private val restingBodyCompact: Dp = 48.dp

/** Pass the scrolling state — the collapse is derived here. */
@Composable
fun CurioTearHeader(
    state: LazyListState,
    restingFill: Color,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable (ink: Color) -> Unit)? = null,
    row: (@Composable (ink: Color) -> Unit)? = null,
    glassBackdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier
) {
    CurioTearHeader(
        progress = heroFloatProgress(state),
        restingFill = restingFill,
        title = title,
        onBack = onBack,
        trailing = trailing,
        row = row,
        glassBackdrop = glassBackdrop,
        modifier = modifier
    )
}

/** The same sheet for a hero that leads a grid (Settings' hub, profile previews). */
@Composable
fun CurioTearHeader(
    state: LazyGridState,
    restingFill: Color,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable (ink: Color) -> Unit)? = null,
    row: (@Composable (ink: Color) -> Unit)? = null,
    glassBackdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier
) {
    CurioTearHeader(
        progress = heroFloatProgress(state),
        restingFill = restingFill,
        title = title,
        onBack = onBack,
        trailing = trailing,
        row = row,
        glassBackdrop = glassBackdrop,
        modifier = modifier
    )
}

/**
 * The sheet itself, taking the collapse directly.
 *
 * [glassBackdrop] is accepted so the pages keep ONE call shape and is deliberately
 * unused: a refracting pass needs a shape, and the whole point of this design is
 * that the edge is torn, not drawn.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun CurioTearHeader(
    progress: Float,
    restingFill: Color,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable (ink: Color) -> Unit)? = null,
    row: (@Composable (ink: Color) -> Unit)? = null,
    glassBackdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier
) {
    if (progress <= 0.001f) return
    val p = progress.coerceIn(0f, 1f)
    val density = LocalDensity.current
    val compactWindow = com.curio.app.ui.CurioLayout.isCompact()
    val statusTopDp = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val bodyHeight = lerpDp(
        if (compactWindow) heroBodyCompact else heroBody,
        if (compactWindow) restingBodyCompact else restingBody,
        p
    )
    val totalHeight = statusTopDp + bodyHeight

    // The sheet arrives early (a page scrolled past its hero must be readable at
    // once); the title and controls follow within the first third of the handoff.
    val fillIn = (p / 0.18f).coerceIn(0f, 1f)
    val titleIn = ((p - 0.04f) / 0.30f).coerceIn(0f, 1f)
    val titleScale = 1.14f + (1f - 1.14f) * titleIn
    val titleDropPx = with(density) { ((1f - titleIn) * 10.dp).toPx() }

    // Ink follows the sheet: light type on a dark page colour, the app's own ink on
    // a light one — never a fixed white "and hope".
    val ink = if (restingFill.luminance() < 0.46f) {
        Color.White.copy(alpha = 0.96f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            .graphicsLayer { alpha = fillIn }
    ) {
        CurioTearSurface(
            fill = restingFill,
            progress = p,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // The inset belongs to the CONTENT, so the sheet itself reaches
                    // the top of the window (edge to edge, no colour gap).
                    .padding(top = statusTopDp)
                    .height(bodyHeight),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = TearHeaderMaxWidth)
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        CurioBackButton(
                            onClick = onBack,
                            containerColor = tearHeaderPill(restingFill),
                            contentColor = ink,
                            shadowElevation = 0.dp,
                            disableRipple = true,
                            ambientGlass = false
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    if (row != null) {
                        Box(modifier = Modifier.weight(1f).graphicsLayer { alpha = titleIn }) {
                            row(ink)
                        }
                    } else {
                        if (title != null) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = ink,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .graphicsLayer {
                                        alpha = titleIn
                                        scaleX = titleScale
                                        scaleY = titleScale
                                        translationY = titleDropPx
                                    }
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (trailing != null) {
                            Row(
                                modifier = Modifier.graphicsLayer { alpha = titleIn },
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) { trailing(ink) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The back door's fill on the torn sheet: the hero's own colour lifted, opaque.
 *
 * A translucent fill would let the fibre shadow read through the disc; this keeps
 * the door a solid control sitting on paper, the same recipe the hero's own action
 * pills wear.
 */
@Composable
private fun tearHeaderPill(heroFill: Color): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    return if (dark) {
        lerp(heroFill, Color.White, 0.16f)
    } else {
        lerp(Color(0xFFFDFCF9), heroFill, 0.12f)
    }
}
