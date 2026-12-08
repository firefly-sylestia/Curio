package com.curio.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import com.curio.app.data.CurioPictureStyle
import com.curio.app.data.CurioPixelQuality
import com.curio.app.data.SvgPicture
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.CurioIcons

/**
 * A POST'S PICTURE, drawn from the SVG TEXT the server stored (v513).
 *
 * One composable for every surface that shows a picture a member attached, so a
 * card, a message and a profile picture can never be drawn by two different
 * rules. Two forms exist and both are text:
 *
 * - a **traced** document (vector `<rect>`s) is rendered by Coil's `SvgDecoder`,
 *   which `MainActivity` already registers for the app's own SVG art;
 * - an **embedded** document (a downscaled JPEG in a data URI) is decoded
 *   directly to a bitmap, because pulling the payload out of a string we wrote
 *   is both simpler and exact.
 *
 * Rendering nothing for a blank string is deliberate: a post with no picture
 * must not leave an empty box taking up space on the wall.
 */
@Composable
fun CurioSvgPicture(
    svg: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop
) {
    if (!SvgPicture.isPicture(svg)) return

    val bitmap = remember(svg) { SvgPicture.embeddedBitmap(svg) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale
        )
        return
    }

    val context = LocalContext.current
    val request = remember(svg, context) {
        ImageRequest.Builder(context)
            .data(svg.toByteArray())
            .decoderFactory(SvgDecoder.Factory())
            .crossfade(120)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale
    )
}

/**
 * A PICTURE IN ITS OWN SHAPE (v517).
 *
 * The wall drew every picture into a fixed 180dp band, the post's page into a
 * fixed 220dp one, and both cropped — so a tall screenshot, a 4:3 photograph and
 * a panorama all arrived as the same wide strip with their edges cut off. The
 * document states its own width and height (see [SvgPicture.frameRatio]), so the
 * frame takes the picture's ratio instead: a square is square, an upright photo
 * stands up, a panorama runs wide, and every surface that shows a picture shows
 * the same shape without each one deciding for itself.
 *
 * Only the shapes that would take over a page are held inside a band, and those
 * overflow is cropped by the frame rather than stretched, so nothing is squashed.
 *
 * Blank draws nothing at all, the way [CurioSvgPicture] does.
 */
@Composable
fun CurioPicture(
    svg: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    shape: Shape = RoundedCornerShape(16.dp),
    /** Every posted picture opens full screen; the composer's preview does not. */
    fullscreen: Boolean = true
) {
    if (!SvgPicture.isPicture(svg)) return
    val ratio = remember(svg) { SvgPicture.frameRatio(svg) }
    var open by remember(svg) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .aspectRatio(ratio)
            .clip(shape)
            .then(
                if (fullscreen) {
                    Modifier.clickable { open = true }
                } else {
                    Modifier
                }
            )
    ) {
        CurioSvgPicture(
            svg = svg,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize()
        )
    }
    if (open) {
        CurioPictureViewer(svg = svg, onDismiss = { open = false })
    }
}

/**
 * THE PICTURE, FULL SCREEN (v521).
 *
 * The member reported that a posted image could not be opened at all. This is
 * the door: a dark page, the picture fitted to the window in its own shape,
 * pinch to zoom up to 5×, drag to look around, and the system back gesture
 * closes it. The pixel look keeps its hard edges because the document is drawn
 * as vector rectangles, not as an upscaled thumbnail.
 */
@Composable
fun CurioPictureViewer(svg: String, onDismiss: () -> Unit) {
    var scale by remember(svg) { mutableStateOf(1f) }
    var offset by remember(svg) { mutableStateOf(Offset.Zero) }
    BackHandler(onBack = onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .pointerInput(svg) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val next = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (next <= 1f) {
                            Offset.Zero
                        } else {
                            Offset(
                                (offset.x + pan.x).coerceIn(-1_200f, 1_200f),
                                (offset.y + pan.y).coerceIn(-1_200f, 1_200f)
                            )
                        }
                        scale = next
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            CurioSvgPicture(
                svg = svg,
                contentDescription = "The picture on this post, full screen",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.18f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(18.dp)
                    .size(40.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CurioIcon(
                        name = CurioIcons.Close,
                        contentDescription = "Close the picture",
                        tint = Color.White,
                        size = 20.dp
                    )
                }
            }
        }
    }
}

/**
 * THE COMPOSER'S PICTURE DOOR (v513).
 *
 * One control that states what is attached and offers the two things a poster
 * needs: put a picture on the post, or take it off again. It lives here, beside
 * [CurioSvgPicture], so the surface that SHOWS a picture and the surface that
 * ATTACHES one can never drift apart.
 */
@Composable
fun CurioPictureDoor(
    svg: String,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    style: CurioPictureStyle = CurioPictureStyle.PHOTO,
    onStyle: (CurioPictureStyle) -> Unit = {},
    /** v523 — how fine the pixel look is, when the pixel look is the one chosen. */
    quality: CurioPixelQuality = CurioPixelQuality.DEFAULT,
    onQuality: (CurioPixelQuality) -> Unit = {},
    /**
     * v525 — THE FULL-QUALITY SIZE DIAL, in px on the picture's longest edge.
     * The member asked for "customise and quality change pills": the pixel look
     * has its fineness, and a photograph now has a size — Small (1080) keeps a
     * post light, Sharp (1440) is the default, Max (1920) is what shipped before
     * and is the sharpest a phone screen can show.
     */
    photoEdge: Int = 1440,
    onPhotoEdge: (Int) -> Unit = {}
) {
    val attached = SvgPicture.isPicture(svg)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (attached) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onPick)
                    ) {
                        CurioSvgPicture(
                            svg = svg,
                            contentDescription = "The picture on this post",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Text(
                    text = if (attached) "Picture attached" else "Add a picture",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth().weight(1f).clickable(onClick = onPick)
                )
                if (attached) {
                    Text(
                        text = "Remove",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onClear)
                    )
                }
            }
            if (attached) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Look",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
                    )
                    PictureStylePill(
                        label = "Photo",
                        selected = style == CurioPictureStyle.PHOTO,
                        onClick = { onStyle(CurioPictureStyle.PHOTO) }
                    )
                    PictureStylePill(
                        label = "Curio pixel",
                        selected = style == CurioPictureStyle.PIXEL,
                        onClick = { onStyle(CurioPictureStyle.PIXEL) }
                    )
                }
            }
            // ── v523 — THE PIXEL LOOK HAS A FINENESS ────────────────────
            //
            // The member: *"keep the style but improve the style quality so its
            // more aesthetic"*, and, offered one direction, asked for all three:
            // the same sixteen colours finer, a richer palette, and an even finer
            // grid. So the row appears only while the pixel look is the one
            // chosen — a photograph has nothing to pick here.
            // v525 — and a photograph has a SIZE instead.
            if (attached && style == CurioPictureStyle.PHOTO) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Size",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
                    )
                    PhotoSizePill(label = "Small", edge = 1080, selected = photoEdge, onClick = onPhotoEdge)
                    PhotoSizePill(label = "Sharp", edge = 1440, selected = photoEdge, onClick = onPhotoEdge)
                    PhotoSizePill(label = "Max", edge = 1920, selected = photoEdge, onClick = onPhotoEdge)
                }
            }
            if (attached && style == CurioPictureStyle.PIXEL) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    // v528 — two names now (Rich, Ultra). The row still scrolls:
                    // the door's own pills must never wrap and push the writer
                    // down the page.
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    CurioPixelQuality.entries.forEach { option ->
                        PictureStylePill(
                            label = option.label,
                            selected = option == quality,
                            onClick = { onQuality(option) }
                        )
                    }
                }
            }
        }
    }
}

/** One size pill — selected when the door's current edge is its own. */
@Composable
private fun PhotoSizePill(
    label: String,
    edge: Int,
    selected: Int,
    onClick: (Int) -> Unit
) {
    PictureStylePill(label = label, selected = edge == selected, onClick = { onClick(edge) })
}

/** The two looks, as a matched pair of quiet pills. */
@Composable
private fun PictureStylePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
