package com.curio.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp as lerpDp
import com.curio.app.data.AppPreferences
import com.kyant.backdrop.backdrops.LayerBackdrop
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * ── THE TEAR HEADER (v529) ────────────────────────────────────────────────
 *
 * The member: *"a totally new and shared with much better look and better design…
 * but with same tear design… dynamic collapsing into small tear morphing and
 * beautiful, icons staying on the tear and slowly popping up while I scroll and
 * staying pinned and good position… universal shared header with dynamic and
 * better tablet and phone support… faster and also better compatibility matching
 * with the ui and pages."*
 *
 * So this is a NEW header, not a rework of the floating bar: the page's tear
 * banner scrolls away, and the strip that takes over is a TORN SLIP hanging from
 * the top of the window — same paper-and-tear language as the banner it replaces,
 * never a rounded glass capsule. Its three deliberate differences from the old bar:
 *
 *  1. **THE SILHOUETTE IS A TEAR, AND IT MORPHS.** The slip's bottom edge is the
 *     same seeded soft tear the heroes wear ([tearProfile] — a continuous seeded
 *     wave field, not a random polyline, so it never re-rolls). It arrives DEEP
 *     (14dp of teeth, the banner's own depth) and settles SHALLOW (7dp), so what
 *     the eye reads as the big tear leaving is the same tear tightening into the
 *     small one — a morph, not one surface replacing another.
 *  2. **THE ICONS LIVE ON THE TEAR.** The back chevron, the title and the page's
 *     action pills are inside the slip, not floating beside a capsule — the back
 *     disc is no longer a separate object next to the bar.
 *  3. **THEY POP IN, IN ORDER.** Each group (back → title → actions) has its own
 *     window of [progress], so they rise and fade one after another as the page
 *     scrolls instead of the whole bar fading in as one slab. The reveal is pure
 *     `graphicsLayer` (alpha/scale/translation), so no layout work per frame.
 *
 * **FAST BY CONSTRUCTION.** The slip's box is a FIXED [totalHeight] at every
 * progress — the morph is draw commands inside two paths plus layer transforms, so
 * scrolling never re-measures the header. The path is built from the canvas' own
 * size (never from a composition-time width), so a resize is just one more draw.
 *
 * **PHONE AND TABLET.** The slip is full-bleed and hangs from the WINDOW'S TOP
 * EDGE — it runs up behind the status bar exactly as the torn banners do, so it is
 * a sheet torn off the page's top rather than a slab floating under the status
 * bar. Its CONTENT is capped at [TearHeaderMaxWidth] and centred, which is what a
 * tablet needs: the tear spans the window, the controls do not drift to the far
 * corners. A short window (landscape phone) gets a shorter slip and a shallower
 * tear, so it never eats the little height there is.
 *
 * Call it as a SIBLING of the scrolling list (never inside the captured subtree),
 * passing the list/grid state: [progress] is derived here through the shared
 * [heroFloatProgress] handoff, so a screen hands over one object instead of
 * computing and plumbing a float of its own.
 */

/** The slip's content column on wide windows — the tear spans the whole window,
 *  the controls stay in a readable centred band. */
private val TearHeaderMaxWidth: Dp = 820.dp

/** Fixed tear seed: every page's slip wears the SAME tear pattern (it is the
 *  banner family's seam, not a per-page roll). */
private const val TEAR_HEADER_SEED = 0x7EA5

/** The strip, pinned — pass the scrolling state and the reveal is derived here. */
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

/** The same slip for a hero that leads a grid (Settings' hub, profile previews). */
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
 * The slip itself.
 *
 * [progress] is the hero handoff (0 → 1). At 0 nothing is drawn; as it climbs the
 * slip thickens out of the top edge, its tear deepens and then tightens, its fill
 * goes from the page's hero colour to real liquid glass, and its controls pop in
 * in order. [row] replaces the title + trailing pair for a page whose hero's
 * important controls are a row of doors (the Social wall).
 */
@Composable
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
    // ── THE GLAZING — the page's colour first, real glass second ──────────
    // While the slip is still the hero's torn edge it must READ as the hero, so
    // the fill is solid until the handoff is half done; the glass comes on over
    // the second half, which is the Home hero's own resting-solid → glass
    // handoff (never a translucent slab appearing out of nowhere).
    val glassAlpha = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
    val glassOn = isLiquidGlassPillsActive() && glassBackdrop != null && glassAlpha > 0f
    val compactWindow = com.curio.app.ui.CurioLayout.isCompact()
    val density = LocalDensity.current
    // The slip runs behind the status bar (the heroes' own construction), so the
    // system's own top inset is part of its body, and the content sits below it.
    val statusTop = WindowInsets.statusBars.getTop(density)
    val statusTopDp = with(density) { statusTop.toDp() }
    // A short window gets a shorter slip: a landscape phone has ~360dp of height
    // and a 70dp pinned band on it is a fifth of the page.
    val bodyHeight = when {
        compactWindow -> 46.dp
        row != null -> 56.dp
        else -> 52.dp
    }
    val maxDepth = if (compactWindow) 9.dp else 14.dp
    // ── THE MORPH — deep teeth arriving, shallow teeth settled ────────────
    val depth = lerpDp(maxDepth, if (compactWindow) 5.dp else 7.dp, p)
    val showSheet = AppPreferences.heroTearSheetState
    val lip = if (showSheet) 3.dp else 0.dp
    // The fixed footprint: the status bar it runs behind, the tab, the deepest the
    // tear can reach, its paper lip and a breath of room for the drop shadow.
    // Never changes with progress — so scrolling never re-measures the header.
    val totalHeight = statusTopDp + bodyHeight + maxDepth + lip + 2.dp

    val depthPx = with(density) { depth.toPx() }
    val bodyPx = with(density) { (statusTopDp + bodyHeight).toPx() }
    val lipPx = with(density) { lip.toPx() }
    val popOffsetPx = with(density) { 10.dp.toPx() }
    val fillIn = (p / 0.16f).coerceIn(0f, 1f)

    // The ink follows the fill: light on the hero colour, the page's own ink once
    // the glass has taken over. Never a fixed white "and hope".
    val heroInk = if (restingFill.luminance() < 0.46f) {
        Color.White.copy(alpha = 0.95f)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val ink = lerp(heroInk, MaterialTheme.colorScheme.onSurface, glassAlpha)
    val sheetColor = if (MaterialTheme.colorScheme.background.luminance() < 0.4f) {
        lerp(restingFill, Color.White, 0.16f)
    } else {
        lerp(Color(0xFFFDFCF9), restingFill, 0.12f)
    }
    val tearShape = TearSlipShape(bodyPx = bodyPx, depthPx = depthPx, seed = TEAR_HEADER_SEED)

    Box(
        modifier = modifier
            .fillMaxWidth()
            // Slide out of the top edge with the handoff, so the slip is pushed
            // down by the page leaving rather than fading in on top of it.
            .graphicsLayer { translationY = -(1f - p) * popOffsetPx * 0.9f }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeight)
                // Shadow BEFORE the fill, and only while the fill is OPAQUE —
                // a translucent fill lets the shadow bleed through as a smudge
                // (the v27n rule).
                .then(
                    if (!glassOn) {
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = tearShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.10f),
                            spotColor = Color.Black.copy(alpha = 0.16f)
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            // ── THE PAPER + THE TEAR ───────────────────────────────────────
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stepPx = 5.dp.toPx().coerceAtLeast(1f)
                val fillPath = buildTearSlipPath(size.width, bodyPx, depthPx, TEAR_HEADER_SEED, stepPx)
                val edgePath = buildTearSlipEdgePath(size.width, bodyPx, depthPx, TEAR_HEADER_SEED, stepPx)
                if (lipPx > 0f) {
                    // The paper lip under the seam — the same under-sheet the
                    // torn banners wear, so the tear stays bright beneath the
                    // hero's colour in every theme.
                    translate(top = lipPx) {
                        drawPath(fillPath, sheetColor)
                    }
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        listOf(lerp(restingFill, Color.White, 0.08f), restingFill)
                    ),
                    alpha = fillIn
                )
                // Hairline rim under the seam — the heroes' own black rim, so the
                // slip sits ON the page instead of melting into it.
                drawPath(
                    path = edgePath,
                    color = Color.Black.copy(alpha = 0.18f * fillIn),
                    style = Stroke(width = 1.1.dp.toPx())
                )
            }
            if (glassOn) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = glassAlpha }
                        .then(
                            Modifier.liquidGlassCapsule(
                                container = restingFill.copy(alpha = 0.94f),
                                washAlpha = 0.58f,
                                backdrop = glassBackdrop,
                                shape = tearShape,
                                blurMultiplier = 1.5f
                            )
                        )
                )
            }
            // ── THE CONTENT, ON THE TEAR ────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = statusTopDp)
                    .height(bodyHeight),
                contentAlignment = Alignment.TopCenter
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = TearHeaderMaxWidth)
                        .fillMaxWidth()
                        .height(bodyHeight)
                        // The hero's own 20dp inset, so the back pill lands where
                        // the banner's pill already sits: the handoff is the same
                        // control at the same place, not a second one nearby.
                        .padding(start = 20.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        Box(modifier = Modifier.tearPop(tearReveal(p, 0), popOffsetPx)) {
                            CurioBackButton(
                                onClick = onBack,
                                // The slip is its own paper, so the pill is a lift
                                // of it: the same OPAQUE recipe the hero action
                                // pills wear (never a translucent fill).
                                containerColor = tearPillFill(restingFill),
                                contentColor = ink,
                                shadowElevation = 0.dp,
                                disableRipple = true,
                                ambientGlass = false
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    if (row != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .tearPop(tearReveal(p, 1), popOffsetPx)
                        ) { row(ink) }
                    } else {
                        if (title != null) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .tearPop(tearReveal(p, 1), popOffsetPx)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (trailing != null) {
                            Row(
                                modifier = Modifier.tearPop(tearReveal(p, 2), popOffsetPx),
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
 * How far one control has arrived, 0 → 1, staggered by [index].
 *
 * **The back pill comes FIRST and at once, on purpose.** The slip's fill takes over
 * the top of the page while the banner's own back pill is still under it, so a back
 * pill that waited its turn would leave the page with no way back for the first
 * stretch of the scroll. It arrives immediately (and in the banner's own 20dp
 * inset), which reads as the same pill staying put while the paper changes under
 * it; the TITLE and the ACTIONS then rise in their own later windows.
 *
 * Progress itself is a span of page scroll, so those two genuinely pop in one after
 * another as the member scrolls instead of appearing together. A smoothstep keeps
 * each arrival soft at both ends (a linear ramp reads mechanical, and an animation
 * spec here would restart every frame).
 */
private fun tearReveal(progress: Float, index: Int): Float {
    val start = when (index) {
        0 -> 0f
        1 -> 0.20f
        else -> 0.34f
    }
    val span = if (index == 0) 0.20f else 0.30f
    val t = ((progress - start) / span).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** The pop: rise, scale and fade from one progress value — layer-only, so no
 *  layout work per frame. */
private fun Modifier.tearPop(reveal: Float, offsetPx: Float): Modifier =
    this.graphicsLayer {
        alpha = reveal
        val scale = 0.84f + 0.16f * reveal
        scaleX = scale
        scaleY = scale
        translationY = (1f - reveal) * offsetPx
    }

/** One action pill's fill on the slip — the hero pill recipe (an OPAQUE lift of
 *  the hero colour), so the controls read as pressed paper rather than glass on
 *  glass while the slip is still solid. */
@Composable
private fun tearPillFill(heroFill: Color): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.4f) {
        lerp(MaterialTheme.colorScheme.surfaceContainerHigh, Color.Black, 0.15f)
    } else {
        lerp(heroFill, Color.White, 0.62f)
    }

/**
 * The tear profile at [t] across the width — a CONTINUOUS seeded wave field (three
 * octaves: two broad undulations plus a fine tooth), so the seam keeps moving
 * across the whole width the way paper actually tears instead of falling into flat
 * plateaus between bites. Deterministic per seed: the slip always tears the same.
 */
private fun tearProfile(t: Float, seed: Int): Float {
    val x = t * 6.2831855f
    val a = 0.5f + 0.5f * sin(x * 2.7f + seed * 0.021f)
    val b = 0.5f + 0.5f * sin(x * 7.1f + seed * 0.037f)
    val c = 0.5f + 0.5f * sin(x * 14.3f + seed * 0.013f)
    return (a * 0.52f + b * 0.31f + c * 0.17f).coerceIn(0f, 1f)
}

/** The number of steps across the seam — ~5dp each ([stepPx]), so the profile's
 *  fine octave reads as a torn edge on a phone and on a tablet without a huge
 *  path. */
private fun tearSteps(width: Float, stepPx: Float): Int =
    (width / stepPx).roundToInt().coerceIn(12, 240)

/** The filled slip silhouette: square at the top (it hangs from the window edge),
 *  torn along the bottom. */
private fun buildTearSlipPath(
    width: Float,
    body: Float,
    depth: Float,
    seed: Int,
    stepPx: Float
): Path {
    val path = Path()
    if (width <= 0f) return path
    val steps = tearSteps(width, stepPx)
    path.moveTo(0f, 0f)
    path.lineTo(width, 0f)
    for (i in steps downTo 0) {
        val t = i / steps.toFloat()
        path.lineTo(width * t, body + depth * tearProfile(t, seed))
    }
    path.close()
    return path
}

/** Just the torn seam, as an open path — what the hairline rim is stroked along
 *  (stroking the filled path would also draw the straight top and sides). */
private fun buildTearSlipEdgePath(
    width: Float,
    body: Float,
    depth: Float,
    seed: Int,
    stepPx: Float
): Path {
    val path = Path()
    if (width <= 0f) return path
    val steps = tearSteps(width, stepPx)
    var first = true
    for (i in steps downTo 0) {
        val t = i / steps.toFloat()
        val x = width * t
        val y = body + depth * tearProfile(t, seed)
        if (first) {
            path.moveTo(x, y)
            first = false
        } else {
            path.lineTo(x, y)
        }
    }
    return path
}

/**
 * The slip as a [Shape] — for the drop shadow and for the glass coat. It builds
 * from the SIZE it is asked for (like the heroes' [SoftTornBottomShape]) rather
 * than from a composition-time width, so a window resize costs one more outline
 * and the header never needs a measurement pass to draw itself.
 */
private class TearSlipShape(
    private val bodyPx: Float,
    private val depthPx: Float,
    private val seed: Int
) : Shape {
    private var cachedSize: Size? = null
    private var cachedOutline: Outline? = null

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        cachedOutline?.let { cached ->
            if (cachedSize == size) return cached
        }
        val stepPx = with(density) { 5.dp.toPx() }.coerceAtLeast(1f)
        val outline = Outline.Generic(buildTearSlipPath(size.width, bodyPx, depthPx, seed, stepPx))
        cachedSize = size
        cachedOutline = outline
        return outline
    }
}
