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
 * So there is ONE recipe for every hero that scrolls away, and it has two halves:
 * [FullBleedHeroItem] draws the hero the way Home draws its banner (edge to edge, never
 * inside the list's 16dp gutter), and [CurioFloatingHeader] keeps the page's own pills
 * floating once the hero has gone — solid page fill at rest, real liquid glass as the
 * page scrolls, the same handoff Home's hero pills make.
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

/**
 * The page's pills, still floating after the hero has scrolled away.
 *
 * Pass it as a SIBLING of the list (never inside the captured subtree) so its glass can
 * sample what the page has behind it. At `progress == 0` it draws nothing. As the hero
 * leaves it fades in wearing the page's OWN fill ([restingFill]) and then crossfades
 * into the app's liquid glass — the same resting-solid → glass handoff Home's hero
 * pills make, instead of a translucent slab appearing out of nowhere.
 *
 * [row] is for a page whose hero's important controls are a ROW rather than a title
 * (the Social wall's Chats / Friends / You / Activity doors); it replaces the
 * title + trailing content inside the bar.
 */
@Composable
fun CurioFloatingHeader(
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
    // The bar's own arrival is the progress; the glazing comes on over its second
    // half, which is what makes the resting state read as the page and the scrolled
    // state read as glass.
    val fade = progress
    val glassAlpha = ((progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
    val shape = RoundedCornerShape(18.dp)
    val ink = MaterialTheme.colorScheme.onSurface
    val barHeight = if (row != null) 58.dp else 52.dp
    val glassMod = if (isLiquidGlassPillsActive() && glassBackdrop != null) {
        Modifier.liquidGlassCapsule(
            container = restingFill.copy(alpha = 0.92f),
            washAlpha = 0.60f,
            backdrop = glassBackdrop,
            shape = shape,
            blurMultiplier = 1.6f
        )
    } else if (isLiquidGlassRequested()) {
        Modifier
            .clip(shape)
            .fauxGlassCapsule(restingFill, corner = 18.dp)
    } else {
        Modifier
            .clip(shape)
            .background(restingFill)
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .graphicsLayer { alpha = fade }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                CurioBackButton(
                    onClick = onBack,
                    containerColor = restingFill,
                    contentColor = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                    disableRipple = true
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(barHeight)
            ) {
                // Resting layer — the page's own colour, so the bar is an extension of
                // the page until the glazing takes over.
                if (glassAlpha < 1f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 1f - glassAlpha }
                            .clip(shape)
                            .background(restingFill)
                    )
                }
                if (glassAlpha > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = glassAlpha }
                            .then(glassMod)
                    )
                }
                if (row != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { row(ink) }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 16.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (title != null) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (trailing != null) {
                            Spacer(Modifier.width(8.dp))
                            Row(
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
