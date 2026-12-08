package com.curio.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * THE TWO LOOKS A PICTURE CAN BE POSTED AS (v521).
 *
 * [PIXEL] is the 320px / 16-colour trace the app has always made — the member
 * called it "very aesthetic" and wants it kept as a filter. [PHOTO] is the
 * high-quality path: the picture embedded at up to 1920px in WebP, still as SVG
 * text so it crosses devices through the same table.
 */
enum class CurioPictureStyle { PHOTO, PIXEL }

/**
 * v523 — THE PIXEL LOOK, AT THE FINENESS A MEMBER PICKS.
 *
 * The member: *"the pixelated quality in curio upload, i like the style but its a
 * little bad ... can we keep the style but improve the style quality so its more
 * aesthetic"*, and, offered one direction, asked for **all three**. So the look is
 * a CHOICE rather than one number, and each entry is a real different picture:
 *
 *  - [CLASSIC] is exactly the look the app has always made: 320px on its long
 *    edge, sixteen colours. The Experiments studio keeps it, because the image it
 *    saves to the gallery is the filter the member liked in the first place.
 *  - [REFINED] is the SAME sixteen colours on a grid a third finer, which is what
 *    turns a staircase edge into a shape. It is what a posted picture gets by
 *    default.
 *  - [RICH] spends the extra on COLOUR instead: thirty-two, on that same finer
 *    grid, so a photograph keeps its gradients rather than banding into stripes.
 *  - [ULTRA] is both: forty colours on the finest grid, for the sharpest pixel
 *    picture the text ceiling will hold.
 *
 * Every one is still a TRACE (merged `<rect>` runs with `crispEdges`), never a
 * resampled photograph: the aesthetic is the whole point.
 */
enum class CurioPixelQuality(
    /** The name the door's pill wears. */
    val label: String,
    /** Longest edge the tracer works at. */
    val edge: Int,
    /** How many colours the palette is cut to. */
    val colours: Int
) {
    CLASSIC("Classic", 320, 16),
    REFINED("Pixel 16", 420, 16),
    RICH("Pixel rich", 420, 32),
    ULTRA("Pixel ultra", 560, 40)
}

/** The pixel studio's answer: the document to store, and the pixels to save. */
data class CurioPixelArt(val svg: String, val bitmap: Bitmap)

/**
 * A PICTURE THAT TRAVELS AS TEXT (v513).
 *
 * Curio's online layer is text only on purpose: no storage bucket, no media
 * columns, no signed URLs. A member asked for pictures anyway — and the shape
 * that fits that contract is an **SVG document stored as a string**, so a card
 * crosses devices through the same table its words do.
 *
 * Two encodings are produced, and [encode] picks between them by SIZE:
 *
 * 1. **Traced (vector).** The image is reduced to a small palette and each
 *    colour is emitted as merged `<rect>` runs. This is what makes a logo, an
 *    icon or an illustration come out as real vector art: a handful of colours
 *    and a few thousand rectangles.
 * 2. **Embedded (still SVG text).** A photograph cannot be vectorised without
 *    turning into path soup — every pixel becomes a shape and the file grows
 *    far past the original. When the traced form is too big, the picture is
 *    stored as a downscaled JPEG inside an SVG `<image>` element instead: the
 *    text stays bounded, the photograph stays recognisable, and it is still one
 *    string in one text column.
 *
 * [embeddedBitmap] reads form 2 back without any SVG renderer (it pulls out the
 * base64 payload), while form 1 is drawn by Coil's `SvgDecoder` — the app
 * already registers it in `MainActivity`.
 *
 * Everything here is deterministic and synchronous: call it from IO, never from
 * a composable's composition.
 */
object SvgPicture {

    /** The database's own ceiling (mirrors `community_cards_svg_len`). */
    const val MAX_CHARS = 3_000_000

    /**
     * Longest edge the TRACER works at — the 320px Curio-pixel look, kept
     * exactly as it shipped because the member likes it as an aesthetic.
     *
     * Tracing costs O(pixels × palette), so the vector path works on a
     * thumbnail; that is precisely what turns a photograph into blocks of
     * colour rather than path soup.
     */
    const val MAX_EDGE = 320

    /** Colours in a traced picture. Sixteen reads as art, not as a broken GIF. */
    private const val TRACE_PALETTE = 16

    /**
     * Where the tracer stops stepping its grid down when a trace will not fit
     * (see [traceWithin]). Below this a pixel look is blocks, not a picture.
     */
    private const val TRACE_FLOOR = 240

    /**
     * Longest edge the HIGH-QUALITY photograph is kept at.
     *
     * 1920 covers a phone's whole display (1080–1440) with room to spare, so a
     * photo opened full screen has no visible pixel steps. The source is never
     * upscaled: a smaller picture keeps every pixel it arrived with.
     */
    private const val PHOTO_EDGE = 1920

    /** WebP quality for the embedded form — sharp, and much smaller than PNG. */
    private const val PHOTO_QUALITY = 92

    /** Where the embedded form stops stepping down: a photograph of noise fits here. */
    private const val MIN_EDGE = 320

    /** Floor for the embedded form's quality while it steps down. */
    private const val MIN_QUALITY = 70

    /** Tallest a framed picture is DRAWN — a portrait phone photo (9:16). */
    const val MIN_FRAME_RATIO = 0.55f

    /** Widest a framed picture is DRAWN — a wide panorama (12:5). */
    const val MAX_FRAME_RATIO = 2.4f

    /** The dimensions every document this object writes states in its root tag. */
    private val VIEW_BOX = Regex("viewBox\\s*=\\s*\"0 0 ([0-9.]+) ([0-9.]+)\"")

    /**
     * READS A PICKED IMAGE, in the style the poster chose (v521).
     *
     * [CurioPictureStyle.PIXEL] is the 320px / 16-colour trace the app has
     * always made — kept because the member likes it as a look. [PHOTO] is the
     * new high-quality path: a 1920px WebP embedded in the SVG text, which is
     * sharp when opened full screen and still crosses devices as one string.
     *
     * Null when the URI cannot be decoded (a deleted file, a permission that
     * was never granted) — the caller reports that rather than posting a card
     * with an empty picture.
     */
    fun fromUri(
        context: Context,
        uri: Uri,
        style: CurioPictureStyle = CurioPictureStyle.PHOTO,
        /** How fine a PIXEL trace is — see [CurioPixelQuality]. */
        quality: CurioPixelQuality = CurioPixelQuality.REFINED,
        /**
         * v525 — HOW LARGE a full-quality picture is kept, in px on its longest
         * edge (the composer's Size dial: 1080 / 1440 / 1920). Only the PHOTO
         * path reads it; a pixel trace has its own grid and palette.
         */
        photoEdge: Int = PHOTO_EDGE
    ): String? = runCatching {
        val bounds = boundsOf(context, uri) ?: return null
        when (style) {
            CurioPictureStyle.PIXEL -> {
                val source = decodeAt(context, uri, bounds, quality.edge) ?: return null
                val traced = traceWithin(source, quality)
                source.recycle()
                if (traced.length in 1..MAX_CHARS) traced else pixelFallback(context, uri, bounds)
            }
            CurioPictureStyle.PHOTO -> {
                val source = decodeAt(context, uri, bounds, photoEdge.coerceIn(720, PHOTO_EDGE)) ?: return null
                val document = embedded(source)
                source.recycle()
                document
            }
        }
    }.getOrNull()

    /** A pixel trace that outgrew the ceiling still gets a picture. */
    private fun pixelFallback(
        context: Context,
        uri: Uri,
        bounds: BitmapFactory.Options
    ): String? {
        val source = decodeAt(context, uri, bounds, PHOTO_EDGE) ?: return null
        return embedded(source).also { source.recycle() }
    }

    /**
     * THE PIXEL STUDIO'S INPUT — both halves of the look, from one decode.
     *
     * [svg] is the document the app stores and draws; [bitmap] is the same
     * palette image as pixels, which is what the Experiments screen saves to
     * the gallery (a vector document cannot be written to a photo gallery
     * directly). Null when the URI cannot be read.
     */
    fun pixelArt(
        context: Context,
        uri: Uri,
        quality: CurioPixelQuality = CurioPixelQuality.CLASSIC
    ): CurioPixelArt? = runCatching {
        val bounds = boundsOf(context, uri) ?: return null
        val source = decodeAt(context, uri, bounds, quality.edge) ?: return null
        val palette = paletteOf(pixelsOf(source), quality.colours)
        if (palette.isEmpty()) {
            source.recycle()
            return null
        }
        val quantized = quantize(source, palette)
        val svg = trace(source, palette)
        source.recycle()
        CurioPixelArt(svg = svg, bitmap = quantized)
    }.getOrNull()

    /** The picture's own pixel size, read without allocating the bitmap. */
    private fun boundsOf(context: Context, uri: Uri): BitmapFactory.Options? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        return bounds.takeIf { it.outWidth > 0 && it.outHeight > 0 }
    }

    /**
     * [uri] decoded so that its LONGEST edge is [maxEdge] — and its ratio left
     * exactly as the picture has it: only a scale factor is applied, never a
     * crop and never a box.
     */
    private fun decodeAt(
        context: Context,
        uri: Uri,
        bounds: BitmapFactory.Options,
        maxEdge: Int
    ): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        val scaled = scaleDown(decoded, maxEdge)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /**
     * Turns a bitmap into an SVG document, preferring the traced form and
     * falling back to the embedded one when tracing would blow the budget.
     */
    fun encode(
        source: Bitmap,
        style: CurioPictureStyle = CurioPictureStyle.PIXEL,
        quality: CurioPixelQuality = CurioPixelQuality.REFINED
    ): String {
        if (source.width <= 0 || source.height <= 0) return ""
        if (style == CurioPictureStyle.PHOTO) return embedded(source)
        val traced = traceWithin(source, quality)
        if (traced.length in 1..MAX_CHARS) return traced
        return embedded(source)
    }

    /**
     * A trace that FITS the text ceiling, at the finest grid it can hold.
     *
     * A finer grid means more rectangles, and a busy picture at
     * [CurioPixelQuality.ULTRA] can pass [MAX_CHARS] — so the GRID steps down a
     * fifth at a time until the document fits, and only a picture that will not
     * fit even at [TRACE_FLOOR] answers "" (the caller then keeps the picture as
     * an embedded one, see [pixelFallback]). The PALETTE never steps down: the
     * colours are the look the member chose, the resolution is only what the
     * table can carry.
     */
    private fun traceWithin(source: Bitmap, quality: CurioPixelQuality): String {
        var edge = quality.edge
        var bitmap = scaleDown(source, edge)
        var owned = bitmap !== source
        while (true) {
            val palette = paletteOf(pixelsOf(bitmap), quality.colours)
            val traced = if (palette.isEmpty()) "" else trace(bitmap, palette)
            if (traced.length in 1..MAX_CHARS) {
                if (owned) bitmap.recycle()
                return traced
            }
            if (edge <= TRACE_FLOOR) {
                if (owned) bitmap.recycle()
                return traced
            }
            edge = max(TRACE_FLOOR, (edge * 4) / 5)
            val smaller = scaleDown(bitmap, edge)
            if (owned) bitmap.recycle()
            bitmap = smaller
            owned = true
        }
    }

    /** True when [svg] looks like a document we wrote (a card may carry none). */
    fun isPicture(svg: String): Boolean =
        svg.isNotBlank() && svg.trimStart().startsWith("<svg", ignoreCase = true)

    /**
     * The document's own width ÷ height, read from the `viewBox` it states.
     *
     * A picture is not one shape: a screenshot is tall, a camera photograph is
     * usually 4:3 or 3:2, a phone held upright is 9:16, a panorama runs wide.
     * Every document this object writes carries its real dimensions, so a
     * surface can draw the picture in the shape it actually has instead of
     * squeezing it into one band. [fallback] answers for a document that says
     * nothing about its size.
     */
    fun ratioOf(svg: String, fallback: Float = 1f): Float {
        val match = VIEW_BOX.find(svg) ?: return fallback
        val width = match.groupValues[1].toFloatOrNull() ?: return fallback
        val height = match.groupValues[2].toFloatOrNull() ?: return fallback
        if (width <= 0f || height <= 0f) return fallback
        return width / height
    }

    /**
     * The ratio a framed picture is DRAWN at — [ratioOf] held inside
     * [MIN_FRAME_RATIO]..[MAX_FRAME_RATIO].
     *
     * Every ordinary picture lands exactly on its own shape: 3:2 is 1.5, an
     * upright phone photo is 0.56, a square is 1, a 4:5 portrait is 0.8. The
     * band only catches shapes that would otherwise take over the page (a 9:1
     * strip of sky, a 1:6 screenshot of a chat), and the excess is CROPPED by
     * the frame rather than stretched, so no picture is ever squashed.
     */
    fun frameRatio(svg: String): Float =
        ratioOf(svg).coerceIn(MIN_FRAME_RATIO, MAX_FRAME_RATIO)

    /**
     * The bitmap inside an EMBEDDED document, or null for a traced one (that
     * one is rendered by Coil's SVG decoder, and decoding it by hand here would
     * be a second renderer to keep honest).
     */
    fun embeddedBitmap(svg: String): Bitmap? {
        val marker = "base64,"
        val at = svg.indexOf(marker)
        if (at < 0) return null
        val start = at + marker.length
        val quote = svg.indexOf('"', start)
        val chevron = svg.indexOf('<', start)
        val end = when {
            quote > start -> quote
            chevron > start -> chevron
            else -> svg.length
        }
        if (end <= start) return null
        return runCatching {
            val bytes = Base64.decode(svg.substring(start, end), Base64.DEFAULT)
            if (bytes.isEmpty()) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    // ── the tracer ──────────────────────────────────────────────────────────

    /**
     * Palette + merged rectangles.
     *
     * Runs are merged DOWNWARDS as well as across, which is the difference
     * between a few thousand rectangles and one per pixel run: a flat area
     * becomes a single tall `<rect>` instead of a stack of one-row strips.
     */
    private fun trace(source: Bitmap, knownPalette: IntArray? = null): String {
        val width = source.width
        val height = source.height
        val pixels = pixelsOf(source)

        val palette = knownPalette ?: paletteOf(pixels, TRACE_PALETTE)
        if (palette.isEmpty()) return ""
        val index = IntArray(pixels.size) { nearestIndex(palette, pixels[it]) }

        val body = StringBuilder()
        for (colour in palette.indices) {
            val open = HashMap<Long, Int>()
            for (y in 0..height) {
                val runs = ArrayList<Long>()
                if (y < height) {
                    var x = 0
                    while (x < width) {
                        if (index[y * width + x] == colour) {
                            val start = x
                            while (x < width && index[y * width + x] == colour) x++
                            runs.add((start.toLong() shl 16) or (x - start).toLong())
                        } else {
                            x++
                        }
                    }
                }

                // Close the runs that stopped on this row.
                val iterator = open.entries.iterator()
                while (iterator.hasNext()) {
                    val entry = iterator.next()
                    if (runs.binarySearch(entry.key) < 0) {
                        appendRect(body, entry.key, entry.value, y, palette[colour])
                        iterator.remove()
                    }
                }
                // Open the runs that started on this row.
                for (run in runs) {
                    if (!open.containsKey(run)) open[run] = y
                }
            }
        }

        return buildString {
            append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ")
            append(width).append(' ').append(height)
            append("\" width=\"").append(width).append("\" height=\"").append(height)
            append("\" shape-rendering=\"crispEdges\">")
            append(body)
            append("</svg>")
        }
    }

    private fun appendRect(out: StringBuilder, run: Long, top: Int, bottom: Int, colour: Int) {
        val x = (run shr 16).toInt()
        val width = (run and 0xFFFF).toInt()
        val height = bottom - top
        if (width <= 0 || height <= 0) return
        out.append("<rect x=\"").append(x)
            .append("\" y=\"").append(top)
            .append("\" width=\"").append(width)
            .append("\" height=\"").append(height)
            .append("\" fill=\"#").append(hex(colour)).append("\"/>")
    }

    /** The most common colours, coarsely binned — deterministic, no dithering. */
    private fun pixelsOf(source: Bitmap): IntArray {
        val pixels = IntArray(source.width * source.height)
        source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
        return pixels
    }

    /** The palette's colours, applied to every pixel — the saved pixel look. */
    private fun quantize(source: Bitmap, palette: IntArray): Bitmap {
        val pixels = pixelsOf(source)
        val quantized = IntArray(pixels.size) { nearestIndex(palette, pixels[it]) }
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        out.setPixels(
            IntArray(quantized.size) { palette[quantized[it]] },
            0,
            source.width,
            0,
            0,
            source.width,
            source.height
        )
        return out
    }

    private fun paletteOf(pixels: IntArray, limit: Int): IntArray {
        val counts = IntArray(32 * 32 * 32)
        for (pixel in pixels) {
            if (Color.alpha(pixel) < 24) continue
            counts[bin(pixel)]++
        }
        val keys = counts.indices
            .filter { counts[it] > 0 }
            .sortedByDescending { counts[it] }
            .take(limit)
        if (keys.isEmpty()) return IntArray(0)
        return keys.map { key ->
            val red = ((key shr 10) and 31) * 255 / 31
            val green = ((key shr 5) and 31) * 255 / 31
            val blue = (key and 31) * 255 / 31
            Color.rgb(red, green, blue)
        }.toIntArray()
    }

    private fun bin(pixel: Int): Int =
        ((Color.red(pixel) shr 3) shl 10) or
            ((Color.green(pixel) shr 3) shl 5) or
            (Color.blue(pixel) shr 3)

    private fun nearestIndex(palette: IntArray, pixel: Int): Int {
        val red = Color.red(pixel)
        val green = Color.green(pixel)
        val blue = Color.blue(pixel)
        var best = 0
        var bestDistance = Int.MAX_VALUE
        for (index in palette.indices) {
            val candidate = palette[index]
            val dr = red - Color.red(candidate)
            val dg = green - Color.green(candidate)
            val db = blue - Color.blue(candidate)
            val distance = dr * dr + dg * dg + db * db
            if (distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        return best
    }

    private fun hex(colour: Int): String = String.format(
        "%02X%02X%02X",
        Color.red(colour),
        Color.green(colour),
        Color.blue(colour)
    )

    // ── the embedded fallback ───────────────────────────────────────────────

    /**
     * A photograph as SVG text: one `<image>` whose `href` is a data URI,
     * stepped down until the document fits [MAX_CHARS].
     *
     * This is the honest form of "PNG/JPG converted to SVG" for a picture that
     * is not flat art — vectorising a photograph produces a bigger, mangled
     * file, while this keeps the same visual result in bounded text.
     *
     * THE CEILING IS ENFORCED HERE TOO, and that is not belt-and-braces: the
     * traced document is measured in [encode], but this one is produced AFTER
     * that measurement, so it was the one path that could leave the encoder over
     * the database's `community_cards_svg_len` check — a detailed photograph
     * base64s to several times the original bytes, and the post then failed at
     * the last step with `new row … violates check constraint
     * community_cards_svg_len` after the words were written and the picture was
     * already showing in the preview. So the resolution and the quality step
     * down until the document fits; at [MIN_EDGE] even noise is tens of
     * thousands of characters, so this always ends.
     */
    private fun embedded(source: Bitmap): String {
        var edge = PHOTO_EDGE
        var quality = PHOTO_QUALITY
        while (true) {
            val document = embeddedAt(source, edge, quality)
            if (document.length <= MAX_CHARS || edge <= MIN_EDGE) return document
            edge = max(MIN_EDGE, edge / 2)
            quality = max(MIN_QUALITY, quality - 15)
        }
    }

    /** One attempt at the embedded form: [source] as WebP of [edge] at [quality]. */
    private fun embeddedAt(source: Bitmap, edge: Int, quality: Int): String {
        val scaled = scaleDown(source, edge)
        // The document states the PICTURE's own dimensions, which keep its
        // ratio exactly (a scale is all [scaleDown] does) — that is what every
        // surface reads back to draw it in its own shape.
        val width = scaled.width
        val height = scaled.height
        val stream = ByteArrayOutputStream()
        // WebP at the same quality is materially smaller than JPEG, which is
        // what lets a 1920px photograph fit the text ceiling. WEBP_LOSSY is
        // API 30+; WEBP is the same lossy encoder on older phones.
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        scaled.compress(format, quality, stream)
        if (scaled !== source) scaled.recycle()
        val payload = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
        return buildString {
            append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 ")
            append(width).append(' ').append(height)
            append("\" width=\"").append(width).append("\" height=\"").append(height)
            append("\"><image width=\"").append(width).append("\" height=\"").append(height)
            append("\" preserveAspectRatio=\"xMidYMid slice\" href=\"data:image/webp;base64,")
            append(payload)
            append("\"/></svg>")
        }
    }

    // ── plumbing ────────────────────────────────────────────────────────────

    private fun sampleSize(width: Int, height: Int, maxEdge: Int): Int {
        // Decode at the smallest power-of-two sample that still leaves at
        // least ~1.5× the target edge, then scale once. The old test could
        // ask a 4000px camera photo to decode at full size (4000px / 2 is
        // below a 1920 target), which is a 64 MB bitmap on the way to a
        // 1920px picture.
        var sample = 1
        val edge = max(width, height)
        while (edge / (sample * 2) >= maxEdge * 0.75f) sample *= 2
        return sample
    }

    private fun scaleDown(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val edge = max(bitmap.width, bitmap.height)
        if (edge <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / edge
        val width = max(1, (bitmap.width * ratio).toInt())
        val height = max(1, (bitmap.height * ratio).toInt())
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
}
