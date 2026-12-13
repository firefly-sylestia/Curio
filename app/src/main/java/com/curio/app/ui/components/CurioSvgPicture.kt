package com.curio.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.text.font.FontWeight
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
    // ── v548 — THE PREVIEW IS THE PICTURE, AT ITS OWN SIZE ───────────────
    //
    // The member: *"better photo bigger preview"*. The old door drew a 52dp
    // thumbnail in a row of words, so the picture a member had just picked was
    // the smallest thing on the composer. The preview is now the width of the
    // page in the picture's OWN shape (a tall photo stands up, a panorama runs
    // wide, nothing is cropped — `ContentScale.Fit` on a soft plate), and a tap
    // opens it full screen through the same viewer a posted picture uses, so the
    // new frame is a door rather than a larger thumbnail.
    var viewerOpen by remember(svg) { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (attached) "Picture" else "Add a picture",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onPick)
                )
                if (attached) {
                    DoorWord("Change", onPick)
                    DoorWord("Remove", onClear)
                }
            }
            if (attached) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Bounded: a picture's own shape, held to a band the
                        // composer can live with (never the whole page).
                        .aspectRatio(SvgPicture.frameRatio(svg).coerceIn(0.86f, 2.0f))
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.10f))
                        .clickable(onClickLabel = "View the picture") { viewerOpen = true }
                ) {
                    CurioSvgPicture(
                        svg = svg,
                        contentDescription = "The picture on this post",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                // ── THE LOOK, AS ONE SWITCH ───────────────────────────────
                // The two looks were two loose pills beside a small "Look" word;
                // they are one full-width two-part switch now, so the choice reads
                // as a setting rather than as two buttons that happen to sit there.
                PictureLookSwitch(style = style, onStyle = onStyle)
                Text(
                    text = if (style == CurioPictureStyle.PHOTO) photoSizeCaption(photoEdge)
                        else pixelCaption(quality),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    // The row still scrolls: a door's pills must never wrap and
                    // push the writer down the page.
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    if (style == CurioPictureStyle.PHOTO) {
                        PictureChoicePill("Small", photoEdge == 1080) { onPhotoEdge(1080) }
                        PictureChoicePill("Sharp", photoEdge == 1440) { onPhotoEdge(1440) }
                        PictureChoicePill("Max", photoEdge == 1920) { onPhotoEdge(1920) }
                    } else {
                        CurioPixelQuality.entries.forEach { option ->
                            PictureChoicePill(option.label, option == quality) { onQuality(option) }
                        }
                    }
                }
            }
        }
    }
    if (viewerOpen) {
        CurioPictureViewer(svg = svg, onDismiss = { viewerOpen = false })
    }
}

/** A quiet word-action on the door ("Change" / "Remove") — text only, in the
 *  accent, with its own touch target. */
@Composable
private fun DoorWord(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    )
}

/** The one line that names the chosen size or fineness, in the member's words. */
private fun photoSizeCaption(edge: Int): String = when (edge) {
    1080 -> "Small · 1080 px · light to send"
    1920 -> "Max · 1920 px · sharpest a phone shows"
    else -> "Sharp · 1440 px · the everyday pick"
}

private fun pixelCaption(quality: CurioPixelQuality): String = when (quality) {
    CurioPixelQuality.ULTRA -> "Pixel ultra · 40 colours · the finest grain"
    else -> "Pixel rich · 32 colours · the default look"
}

/** PHOTO or CURIO PIXEL as one two-part switch: the chosen half fills on a calm
 *  spring, the words carry the state, and both halves are a full touch target. */
@Composable
private fun PictureLookSwitch(
    style: CurioPictureStyle,
    onStyle: (CurioPictureStyle) -> Unit
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        LookSegment(
            label = "Photo",
            selected = style == CurioPictureStyle.PHOTO,
            modifier = Modifier.weight(1f)
        ) { onStyle(CurioPictureStyle.PHOTO) }
        LookSegment(
            label = "Curio pixel",
            selected = style == CurioPictureStyle.PIXEL,
            modifier = Modifier.weight(1f)
        ) { onStyle(CurioPictureStyle.PIXEL) }
    }
}

@Composable
private fun LookSegment(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    val fill by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        else Color.Transparent,
        animationSpec = spring(dampingRatio = 1f, stiffness = 420f),
        label = "pictureLookFill"
    )
    val ink by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 1f, stiffness = 420f),
        label = "pictureLookInk"
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(fill)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = ink,
            maxLines = 1
        )
    }
}

/** One quality pill — larger than the old ones so it is a real target, filled in
 *  the accent when it is the one in use. */
@Composable
private fun PictureChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        else MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}
