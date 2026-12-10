package com.curio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlin.math.roundToInt

/**
 * ── THE SCROLLING HERO (v527) ─────────────────────────────────────────────
 *
 * The member: *"the new non sticky pages ... they are cut from sides, compare it with
 * home screen see whats different use home screen formula and make it shared with
 * different heights ... the chat profile pills etc stay floating when scrolled away,
 * and make sure its liquid glass and when they are resting they are the background
 * color and smoothly fades to liquid glass like home page hero"*.
 *
 * So there is ONE recipe for every hero that scrolls away: [FullBleedHeroItem]
 * draws the hero the way Home draws its banner (edge to edge, never inside the
 * list's 16dp gutter), and [heroFloatProgress] is the handoff that the pinned
 * header ([CurioPageHeader], its own file) reads to know when the hero has gone.
 * v529 — the floating bar this file used to hold is deleted: the pinned header is
 * the torn slip in `CurioPageHeader.kt`, which carries the same program.
 */

/**
 * The Home formula for a hero that lives INSIDE a scrolling list: the list's edge
 * padding would inset the banner from both sides ("cut from the sides"), so this
 * measures the slot's real distance from the window's left edge and the window's real
 * width, then shifts/resizes by exactly those values. The tear reaches both screen
 * edges again (the Pet Designer v179 trick, shared by every settings-family hero since
 * v257 and by every scrolling hero since v527).
 *
 * Pixel-perfect under any nesting (list content padding, wide-window centering, future
 * outer paddings). [edgePad] is unused by the measurement and kept only so call sites
 * read the same as they always did.
 */
@Composable
fun FullBleedHeroItem(
    edgePad: Dp = 0.dp,
    hero: @Composable () -> Unit
) {
    var shiftLeftPx by remember { mutableFloatStateOf(0f) }
    var viewportWidthDp by remember { mutableStateOf(Dp.Unspecified) }
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val root = coords.findRootCoordinates()
                val leftInset = coords.positionInRoot().x - root.positionInRoot().x
                shiftLeftPx = leftInset
                viewportWidthDp = with(density) { root.size.width.toFloat().toDp() }
            }
    ) {
        if (viewportWidthDp != Dp.Unspecified) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(-shiftLeftPx.roundToInt(), 0) }
                    .requiredWidth(viewportWidthDp)
            ) { hero() }
        }
    }
}

/**
 * How far the hero has scrolled away, 0 → 1. The bar appears over the LAST
 * [revealDp] of the hero: at 0 the hero still owns the top of the page, at 1 the bar
 * has fully taken over. Item 0 must be the hero (every screen places it there).
 *
 * This reads the list's layout info, which is snapshot state, so a caller recomposes
 * only when the scroll actually moves.
 */
@Composable
fun heroFloatProgress(
    state: LazyListState,
    revealDp: Dp = 128.dp
): Float {
    val density = LocalDensity.current
    val revealPx = with(density) { revealDp.toPx() }
    val barClearancePx = with(density) { 72.dp.toPx() }
    val info = state.layoutInfo
    val first = info.visibleItemsInfo.firstOrNull() ?: return 0f
    if (first.index > 0) return 1f
    // The hero is the first item, so its own height is the distance it can travel
    // before the bar's slot is free. The bar sits under the status bar with a 6dp
    // margin, so ~72dp of chrome is the point where the handoff should be complete.
    val travel = (info.viewportStartOffset - first.offset).toFloat()
    val donePx = (first.size - barClearancePx).coerceAtLeast(1f)
    val startPx = (donePx - revealPx).coerceAtLeast(0f)
    return ((travel - startPx) / (donePx - startPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
}

/** The same 0 → 1 handoff for a hero that leads a [LazyGridState] (Settings' hub,
 *  the Social profile's previews, the share hub). */
@Composable
fun heroFloatProgress(
    state: LazyGridState,
    revealDp: Dp = 128.dp
): Float {
    val density = LocalDensity.current
    val revealPx = with(density) { revealDp.toPx() }
    val barClearancePx = with(density) { 72.dp.toPx() }
    val info = state.layoutInfo
    val first = info.visibleItemsInfo.firstOrNull() ?: return 0f
    if (first.index > 0) return 1f
    // v527 fix — a GRID item's offset is an IntOffset (x, y), not an Int like a
    // list item's: the handoff only ever depends on the vertical travel.
    val travel = (info.viewportStartOffset - first.offset.y).toFloat()
    val donePx = (first.size.height - barClearancePx).coerceAtLeast(1f)
    val startPx = (donePx - revealPx).coerceAtLeast(0f)
    return ((travel - startPx) / (donePx - startPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
}
