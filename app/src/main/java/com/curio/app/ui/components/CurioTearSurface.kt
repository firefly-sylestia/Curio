package com.curio.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/**
 * ── THE TEAR (v536) ───────────────────────────────────────────────────────
 *
 * The app's bottom tear is the one paper gesture the member has never asked us to
 * remove, so the new header wears it too — at its FOOT, where the page meets the
 * bar, the way a sheet of paper tears away from the page under it.
 *
 * **It is one primitive, used by every header.** [CurioTearHeader] draws itself
 * with it, and so does the toolbar adapter, so a torn edge looks the same on a
 * notes page, in Settings and on the wall. Nothing about the old tear header is
 * here: that was a SILHOUETTE (a paper slip with cut teeth) judged as a shape.
 * This is an EDGE — the page's own colour ending in a rough fibre line over the
 * content, with no corners, no lip and no second surface arriving.
 *
 * ## What [progress] does
 *
 * `progress` is the collapse (0 → 1). At rest the fibre is at its deepest
 * ([TEAR_DEPTH_DP]) and clearly hand-torn: three sine octaves of different
 * wavelengths so no two teeth repeat and the line never reads as a zigzag.
 * As the bar settles the teeth shrink and the same path becomes a single crisp
 * hairline — the header's identity does not disappear, it flattens. That is the
 * whole morph, and it costs one path per frame with ~1 path point per 6dp.
 *
 * ## The shadow
 *
 * The tear casts a very short, soft shadow onto the content below it (a 5dp
 * vertical gradient), so the bar reads as paper lying ON the page rather than a
 * stripe drawn into it. No elevation API: the tear is not a rectangle and
 * `Modifier.shadow` would round or square an edge that must stay torn.
 */
private const val TEAR_DEPTH_DP = 9f
private const val TEAR_STEP_PX = 6f

/** The torn foot's depth for a given collapse, in dp. Rough at rest, hairline settled. */
internal fun tearDepthDp(progress: Float): Float =
    TEAR_DEPTH_DP - (TEAR_DEPTH_DP - 0.7f) * progress.coerceIn(0f, 1f)

/** The fibre: three octaves, deterministic, so a scroll never re-rolls the edge. */
private fun fibre(x: Float): Float {
    val a = sin(x * 0.031f + 1.7f) * 0.55f
    val b = sin(x * 0.113f + 0.45f) * 0.30f
    val c = sin(x * 0.0071f + 2.9f) * 0.15f
    return a + b + c
}

/**
 * A page-tone surface whose bottom edge is torn, with [content] laid out inside it.
 *
 * The caller owns the height and the insets: this fills whatever box it is given,
 * paints the tear along that box's last `tearDepth` dp, and leaves the box's own
 * layout to the content. [fill] is the page's hero colour; the top of the surface
 * catches a whisper of light ([tintLift]) so the bar's top edge is not a dead flat
 * band under the status bar.
 */
@Composable
fun CurioTearSurface(
    fill: Color,
    progress: Float,
    modifier: Modifier = Modifier,
    tintLift: Float = 0.06f,
    content: @Composable BoxScope.() -> Unit
) {
    val depthPx = with(LocalDensity.current) { tearDepthDp(progress).dp.toPx() }
    val hairlineAlpha = progress.coerceIn(0f, 1f)
    val topTint = lerp(fill, Color.White, tintLift)
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val base = size.height - depthPx
            if (base <= 0f) {
                drawRect(
                    brush = Brush.verticalGradient(0f to topTint, 1f to fill),
                    size = size
                )
                return@Canvas
            }
            // 1. the body, as one gradient: light at the top, the page's own colour
            //    from 55% down, so the eye reads depth without a second band.
            drawRect(
                brush = Brush.verticalGradient(
                    0f to topTint,
                    0.55f to fill,
                    1f to fill
                ),
                size = androidx.compose.ui.geometry.Size(size.width, base + depthPx * 0.35f)
            )
            // 2. the fibre path across the full width, closing above itself.
            val torn = Path().apply {
                moveTo(0f, base + fibre(0f) * depthPx * 0.5f)
                var x = 0f
                while (x <= size.width) {
                    lineTo(x, base + fibre(x) * depthPx * 0.5f)
                    x += TEAR_STEP_PX
                }
                lineTo(size.width, base + fibre(size.width) * depthPx * 0.5f)
                lineTo(size.width, 0f)
                lineTo(0f, 0f)
                close()
            }
            drawPath(torn, fill)
            // 3. the torn edge itself: a darker fibre line, and a very short shadow
            //    under it so the paper sits ON the page. It fades as the tear
            //    flattens, leaving the hairline the member asked for.
            var x = 0f
            var prev = Offset(0f, base + fibre(0f) * depthPx * 0.5f)
            while (x <= size.width) {
                val y = base + fibre(x) * depthPx * 0.5f
                drawLine(
                    color = Color.Black.copy(alpha = 0.10f + 0.06f * hairlineAlpha),
                    start = prev,
                    end = Offset(x, y),
                    strokeWidth = 1.05f
                )
                prev = Offset(x, y)
                x += TEAR_STEP_PX
            }
            val shadow = 5.dp.toPx()   // DrawScope IS a Density — never a Local read here
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.10f),
                    base to Color.Black.copy(alpha = 0.06f),
                    base + shadow to Color.Transparent
                ),
                topLeft = Offset(0f, base),
                size = androidx.compose.ui.geometry.Size(size.width, shadow)
            )
        }
        content()
    }
}
