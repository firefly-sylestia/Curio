package com.curio.app.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import com.kyant.backdrop.backdrops.LayerBackdrop

/**
 * ── THE PAGE HEADER (v532) ────────────────────────────────────────────────
 *
 * The member rejected the v529 torn slip outright: *"i didnt like the uncollapsed
 * header design … rethink and recreate a new header design not use the old one.
 * the old one is ugly."* Fair — the slip was a SILHOUETTE (a paper shape with cut
 * teeth), and a silhouette is the thing the eye judges first. So this header has
 * **no silhouette at all**.
 *
 * ## The idea: a scrim, not a shape
 *
 * The pinned bar is a soft page-tone SCRIM that fades out of the top edge of the
 * window: a vertical gradient in the page's own hero colour, fully opaque behind
 * the status bar and dissolving to nothing along its bottom edge, with one
 * hairline where the colour ends. There is no corner radius to like or dislike,
 * no cut edge, no paper lip, no second surface arriving — only the page tinting
 * toward its own top as the banner leaves.
 *
 * It is the same construction every premium mobile bar uses for exactly this
 * reason (a blurred tint behind a centred title reads as "part of the page",
 * while any drawn shape reads as another object on top of it), and it costs a
 * single gradient rect plus a 1dp line per frame — no paths, no re-measure, and
 * nothing that can clip oddly at a corner.
 *
 * ## The title
 *
 * ONE centred, bold title that CONDENSES as the handoff completes: it starts at
 * 1.12× and settles at 1.0 through a `graphicsLayer` scale, so the page's name
 * arrives with the bar rather than being swapped for a second, smaller label.
 * The layout slot never changes, so the collapse is free.
 *
 * ## The controls stay put
 *
 * The back door and the trailing actions are laid out once, in their final
 * positions, from the first frame — they fade up together (the back door first,
 * because a page whose banner has scrolled away must never be without a way back).
 * Nothing is staggered into "groups popping in"; the bar simply becomes legible.
 *
 * ## Phone and tablet
 *
 * The scrim spans the window; its CONTENT is capped at [PageHeaderMaxWidth] and
 * centred, so a tablet's controls do not drift to the far corners. A short window
 * (landscape phone) gets a shorter body so the bar never eats the page.
 *
 * Call it as a SIBLING of the scrolling list (never inside the captured subtree),
 * passing the list/grid state: [progress] comes from the shared
 * [heroFloatProgress] handoff, so a screen hands over one object instead of
 * plumbing a float of its own.
 */

/** The header's content column on wide windows — the scrim spans the window,
 *  the controls stay in a readable centred band. */
private val PageHeaderMaxWidth: Dp = 820.dp

/** The strip, pinned — pass the scrolling state and the reveal is derived here. */
@Composable
fun CurioPageHeader(
    state: LazyListState,
    restingFill: Color,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable (ink: Color) -> Unit)? = null,
    row: (@Composable (ink: Color) -> Unit)? = null,
    glassBackdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier
) {
    CurioPageHeader(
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

/** The same bar for a hero that leads a grid (Settings' hub, profile previews). */
@Composable
fun CurioPageHeader(
    state: LazyGridState,
    restingFill: Color,
    title: String? = null,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable (ink: Color) -> Unit)? = null,
    row: (@Composable (ink: Color) -> Unit)? = null,
    glassBackdrop: LayerBackdrop? = null,
    modifier: Modifier = Modifier
) {
    CurioPageHeader(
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
 * The bar itself.
 *
 * [progress] is the hero handoff (0 → 1). At 0 nothing is drawn; as it climbs the
 * scrim tints in behind the status bar, the title condenses, and the controls
 * become legible — all `graphicsLayer` and one gradient, so a scroll frame costs
 * a rect and a line. [row] replaces the title + trailing pair for a page whose
 * hero's important controls are a row of doors (the Social wall).
 *
 * [glassBackdrop] is accepted for call-site compatibility and is deliberately
 * unused as a refracting pass: a full-width bar would have to declare a shape for
 * `drawBackdrop` (the exact silhouette this design exists to avoid), and the scrim
 * already carries the page's colour. The parameter stays so the 29 pages keep one
 * call shape.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun CurioPageHeader(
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
    // The bar runs behind the status bar, so the system's own top inset is part
    // of its body and the content sits below it.
    val statusTop = WindowInsets.statusBars.getTop(density)
    val statusTopDp = with(density) { statusTop.toDp() }
    val compactWindow = com.curio.app.ui.CurioLayout.isCompact()
    val bodyHeight = if (compactWindow) 48.dp else 56.dp
    val totalHeight = statusTopDp + bodyHeight
    val bodyPx = with(density) { totalHeight.toPx() }
    val liftPx = with(density) { 8.dp.toPx() }

    // The scrim arrives early (a bar the page has scrolled past must be readable
    // at once), the title condenses across the whole handoff.
    val fillIn = (p / 0.22f).coerceIn(0f, 1f)
    val titleIn = ((p - 0.06f) / 0.30f).coerceIn(0f, 1f)
    // (a Float lerp, spelled out: `graphics.lerp` only covers Color/Offset/Size)
    val titleScale = 1.12f + (1f - 1.12f) * titleIn

    // The ink follows the tint: light type on a dark hero colour, the page's own
    // ink on a light one. Never a fixed white "and hope".
    val ink = if (restingFill.luminance() < 0.46f) {
        Color.White.copy(alpha = 0.96f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    // One step brighter than the hero at the very top, so the bar's edge under the
    // status bar catches light the way the banner it replaced did.
    val topTint = lerp(restingFill, Color.White, 0.06f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(totalHeight)
            // Slip out of the top edge with the handoff, so the bar is PUSHED into
            // place by the page leaving rather than fading in over it.
            .graphicsLayer { translationY = -(1f - p) * liftPx }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to topTint,
                    0.55f to restingFill,
                    1f to restingFill.copy(alpha = 0f)
                ),
                alpha = fillIn
            )
            // The hairline where the colour ends — the one edge this design has,
            // and it is a line, not a silhouette.
            if (fillIn > 0f) {
                drawLine(
                    color = Color.Black.copy(alpha = 0.10f * fillIn),
                    start = Offset(0f, bodyPx - 0.5f),
                    end = Offset(size.width, bodyPx - 0.5f),
                    strokeWidth = 1f
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = statusTopDp)
                .height(bodyHeight),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = PageHeaderMaxWidth)
                    .fillMaxWidth()
                    .height(bodyHeight)
                    // The banner's own 20dp inset, so the back door lands where the
                    // banner's pill already sits: the handoff is the same control
                    // in the same place, not a second one nearby.
                    .padding(start = 20.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    CurioBackButton(
                        onClick = onBack,
                        containerColor = pageHeaderPill(restingFill),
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

/**
 * The back door's fill: a lift of the bar's own colour, never a translucent wash.
 *
 * A translucent fill would let the scrim read through the disc and the glyph would
 * lose its edge; this is the OPAQUE recipe the banners' own action pills wear, so
 * the same door that sat on the banner keeps sitting on the bar.
 */
@Composable
private fun pageHeaderPill(heroFill: Color): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    return if (dark) {
        lerp(heroFill, Color.White, 0.16f)
    } else {
        lerp(Color(0xFFFDFCF9), heroFill, 0.12f)
    }
}
