package com.curio.app.ui.theme

import com.curio.app.R
import com.curio.app.data.CategoryFamily
import com.curio.app.data.JournalMood
import com.curio.app.data.MusicService
import com.curio.app.data.SearchEngine
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.material3.Text
import com.curio.app.data.CurioAlivePreferences

/**
 * Curio's icon system — see Curio icon contract.
 *
 * **NO emoji anywhere** in the app. All icons come from the Material Symbols
 * variable font bundled directly in Curio at
 * `app/src/main/res/font/material_symbols_outlined.ttf`.
 *
 * The renderer below is intentionally defensive: a few social glyph names
 * landed after the last font subset pass. They are remapped at render time to
 * already-bundled equivalents until the subset is regenerated, so one missing
 * ligature can never make a whole social surface disappear.
 */
object CurioIcons {
    const val Music = "album"
    const val Movies = "movie"
    const val Books = "menu_book"
    const val VisualArt = "palette"
    const val Science = "science"
    const val Wildcard = "casino"

    const val Menu = "menu"
    const val Home = "home"
    const val Person = "person"
    const val Search = "search"
    const val Settings = "settings"
    const val MoreVert = "more_vert"
    const val Close = "close"
    /**
     * ⚠️ THE BACK CONTROL IS [ChevronLeft], NOT THIS (v468).
     *
     * The member: *"instead of arrow for back button use >< these icons app wide"*.
     * The app had already decided this once and then not followed it: the
     * `CurioBackButton` pill — the most repeated back control in Curio — has drawn
     * the plain chevron since v450, while **eleven** surfaces that build their own
     * back bar were still asking for the arrow-with-a-stem. So the same gesture, a
     * tap that leaves the screen, wore two different glyphs depending on which
     * screen you were on (the reader, Chapter, Journal, Todo, notes, the dictionary,
     * Reader settings, Cabinet v2, Personal canvas, Book review, Edit profile). All
     * eleven ask for `ChevronLeft` now, so there is one back glyph in the app.
     *
     * The constant itself stays: a leftward ARROW is still the right mark for
     * *back/forward through content* (a carousel step, a pager edge) rather than
     * *out of this screen*. A NEW back button should not reach for it.
     */
    const val ArrowBack = "arrow_back"
    const val ArrowForward = "arrow_forward"
    const val ChevronLeft = "chevron_left"
    const val ChevronRight = "chevron_right"
    const val Check = "check"
    const val Add = "add"
    const val Remove = "remove"
    const val AutoAwesome = "auto_awesome"
    const val Tune = "tune"
    const val Inventory2 = "inventory_2"
    const val SearchOff = "search_off"
    const val History = "history"
    const val DragHandle = "drag_handle"
    const val Info = "info"
    const val Edit = "edit"
    const val Shuffle = "shuffle"
    const val GridView = "grid_view"
    const val Apps = "apps"
    const val Lock = "lock"
    const val VisibilityOff = "visibility_off"

    const val PushPin = "push_pin"
    const val Crop = "crop"
    const val Share = "share"
    const val Lightbulb = "lightbulb"
    const val Delete = "delete"
    const val Replay = "replay"
    const val Refresh = "refresh"
    const val Star = "star"
    const val StarOutline = "star"
    const val Bookmark = "bookmark"
    const val BookmarkBorder = "bookmark"
    const val ThumbUp = "thumb_up"
    const val ThumbDown = "thumb_down"

    /**
     * The HEART — one glyph, two states.
     *
     * There is deliberately no `FavoriteBorder`: Curio's bundled Material
     * Symbols subset (see [safeGlyphName]) carries `favorite` but not
     * `favorite_border`, so an outlined heart would render as the literal word.
     * An un-hearted control draws THIS glyph in a muted tone instead.
     */
    const val Favorite = "favorite"
    const val FormatQuote = "format_quote"
    const val FormatBold = "format_bold"
    const val FormatItalic = "format_italic"
    const val FormatUnderline = "format_underlined"

    // `format_strikethrough` is NOT in the bundled subset (measured — see
    // [safeGlyphName]'s note on how to check), so there is deliberately no
    // constant for it: the strike tool draws its own struck-A instead.
    const val FormatHighlight = "format_color_fill"
    const val FormatText = "text_fields"
    const val TextIncrease = "text_increase"
    const val TextDecrease = "text_decrease"
    const val Mic = "mic"
    const val MicNone = "mic"
    const val Image = "image"
    const val Fullscreen = "fullscreen"
    const val AspectRatio = "aspect_ratio"
    // v434 — the reader's own sheet vocabulary. Every one of these was checked
    // against the bundled font's glyph table before it was named here (see the
    // "HOW TO CHECK" note below): `subject`, `auto_stories`, `bedtime` and
    // `nightlight` are all PRESENT, while `crop_portrait` and the whole
    // `format_align_*` family are NOT.
    const val Subject = "subject"
    const val AutoStories = "auto_stories"
    const val Bedtime = "bedtime"
    const val Nightlight = "nightlight"
    const val PhotoSizeSelectLarge = "photo_size_select_large"
    const val PlayArrow = "play_arrow"
    const val TravelExplore = "travel_explore"
    const val YouTubeActivity = "youtube_activity"
    const val MusicNote = "music_note"
    const val OpenInNew = "open_in_new"
    const val PlayCircle = "play_circle"
    const val ContentCopy = "content_copy"

    /**
     * THE SCISSORS (v433).
     *
     * The bundled subset carries `cut` and NOT `content_cut` (measured with the
     * byte probe [safeGlyphName] documents), so the page's copy box asks for the
     * plain name — a `content_cut` here would have drawn the literal words
     * "content_cut" on the button.
     */
    const val ContentCut = "cut"
    const val Pause = "pause"
    const val Stop = "stop"
    const val Timer = "timer"
    // v454 — Lite mode's row in Appearance.
    const val Bolt = "bolt"
    const val KeyboardArrowDown = "keyboard_arrow_down"
    const val KeyboardArrowUp = "keyboard_arrow_up"
    const val ArrowUpward = "arrow_upward"
    const val ArrowDownward = "arrow_downward"
    const val Casino = "casino"
    const val Album = "album"
    const val Movie = "movie"
    const val MenuBook = "menu_book"
    const val Palette = "palette"
    const val ScienceGlyph = "science"
    const val Colorize = "colorize"
    const val Undo = "undo"
    const val Redo = "redo"
    const val Layers = "layers"

    const val LocalCafe = "local_cafe"
    const val FoldedCorner = "auto_stories"
    const val RedMarginLine = "border_clear"

    const val Backup = "backup"
    const val Restore = "history"

    const val ErrorOutline = "error"
    const val BugReport = "bug_report"
    const val Warning = "warning"
    const val Download = "download"
    const val Notifications = "notifications"
    const val BubbleChart = "bubble_chart"
    const val Schedule = "schedule"
    const val LocalFire = "local_fire_department"
    const val DarkMode = "dark_mode"
    const val LightMode = "light_mode"
    const val Contrast = "contrast"

    const val MoodCalm = "self_improvement"
    const val MoodHappy = "sentiment_satisfied"
    const val MoodCurious = "psychology"
    const val MoodInspired = "lightbulb"
    const val MoodTired = "bedtime"
    const val MoodOverwhelmed = "mood_bad"

    const val CalendarToday = "calendar_today"

    const val EmojiEvents = "workspace_premium"
    const val Flag = "flag"
    const val WorkspacePremium = "workspace_premium"
    const val Pets = "pets"
    const val Brush = "brush"
    const val Fill = "format_paint"
    const val Eraser = "ink_eraser"
    const val Keyboard = "keyboard"
    const val Wallpaper = "wallpaper"
    const val TaskAlt = "task_alt"
    const val Database = "database"
    const val SupportAgent = "support_agent"
    const val Note = "edit_note"

    const val Hub = "hub"
    const val Chats = "chat_bubble"
    const val Friends = "groups"
    // ── v538 — GLYPHS FOR THE WALL'S OWN DOORS ─────────────────────────────
    // `groups` is not in the bundled subset and remaps to `person`, so a row that
    // used `person` for BOTH Friends and You drew the same mark twice. `face` is a
    // real glyph in the font (checked against its name table, never guessed) and it
    // is the one that means "this is you" rather than "a member". `scale` is the
    // scale of justice, which is what a moderation queue should wear.
    const val Face = "face"
    const val Scale = "scale"
    const val Send = "send"
    const val MoreHoriz = "more_horiz"
    const val Public = "public"
    const val Notes = "notes"
    const val Screenshot = "photo_camera"
    const val PhotoLibrary = "photo_library"

    fun heroWatermarkSymbols(family: CategoryFamily): List<String> = when (family) {
        CategoryFamily.MUSIC -> listOf("music_note", "library_music", "headphones", "mic", "album", "equalizer", "piano", "radio", "music_video", "queue_music")
        CategoryFamily.MOVIES -> listOf("movie", "videocam", "theater_comedy", "local_movies", "movie_filter", "play_circle", "slow_motion_video", "video_library", "theaters", "smart_display")
        CategoryFamily.BOOKS -> listOf("menu_book", "auto_stories", "library_books", "edit_note", "book", "format_quote", "import_contacts", "local_library", "edit", "menu_open")
        CategoryFamily.VISUAL_ART -> listOf("brush", "palette", "colorize", "photo_library", "museum", "photo_camera", "wallpaper", "architecture", "photo", "landscape")
        CategoryFamily.SCIENCE -> listOf("science", "biotech", "lightbulb", "functions", "psychology", "bubble_chart", "explore", "hub", "online_prediction", "genetics")
        CategoryFamily.ANIME_COMICS -> listOf("smart_display", "movie_filter", "auto_stories", "import_contacts", "menu_book", "play_circle", "theaters", "video_library", "library_books", "star")
        CategoryFamily.GAMES -> listOf("sports_esports", "videogame_asset", "casino", "diamond", "bolt", "workspace_premium", "star", "rocket_launch", "auto_awesome", "explore")
        CategoryFamily.MYTHOLOGY -> listOf("auto_awesome", "star", "nightlight", "public", "spa", "diamond", "bolt", "explore", "rocket_launch", "psychology")
        CategoryFamily.SPORTS -> listOf("sports_soccer", "flag", "workspace_premium", "local_fire_department", "star", "bolt", "public", "explore", "rocket_launch", "spa")
        CategoryFamily.FOOD -> listOf("restaurant", "local_cafe", "local_fire_department", "spa", "star", "auto_awesome", "diamond", "public", "bolt", "explore")
        CategoryFamily.INTERNET -> listOf("public", "hub", "bolt", "star", "auto_awesome", "explore", "rocket_launch", "diamond", "spa", "nightlight")
        CategoryFamily.WILDCARD -> listOf("casino", "auto_awesome", "explore", "bolt", "star", "nightlight", "public", "spa", "diamond", "rocket_launch")
    }

    fun settingsHeroSymbols(): List<String> = listOf("settings", "tune", "dark_mode", "light_mode", "contrast", "palette", "colorize", "backup", "notifications", "layers")

    fun historyHeroSymbols(): List<String> = listOf("history", "schedule", "restore", "replay", "refresh", "timer", "calendar_today", "undo", "auto_stories", "menu_book")

    fun drawerHeroSymbols(): List<String> = listOf("menu", "explore", "auto_awesome", "star", "diamond", "bolt")
}

val JournalMood.glyph: String
    get() = when (this) {
        JournalMood.CALM -> CurioIcons.MoodCalm
        JournalMood.HAPPY -> CurioIcons.MoodHappy
        JournalMood.CURIOUS -> CurioIcons.MoodCurious
        JournalMood.INSPIRED -> CurioIcons.MoodInspired
        JournalMood.TIRED -> CurioIcons.MoodTired
        JournalMood.OVERWHELMED -> CurioIcons.MoodOverwhelmed
    }

/**
 * A GLYPH NAME THAT IS NOT IN THE BUNDLED FONT RENDERS AS NOTHING — OR AS THE
 * WORD ITSELF.
 *
 * HOW TO CHECK, INSTEAD OF GUESSING (this is not theoretical: `visibility` was
 * added on the strength of a guess and the member got a watch button with no
 * mark in it — "the icon is invalid and not showing"):
 *
 * ```
 * python3 - <<'PY'
 * data = open("app/src/main/res/font/material_symbols_outlined.ttf", "rb").read()
 * ...print(token-in-data-with-non-identifier-neighbours)
 * PY
 * ```
 *
 * The name lives in the font's own glyph-name table, so a byte search for the
 * token bounded by non-identifier bytes is the answer. Measured facts from that
 * check (2026-09): `visibility_off`, `check`, `play_arrow`, `done`, `task_alt`,
 * `movie`, `theaters`, `smart_display`, `favorite`, `notes`, `edit_note` and
 * `arrow_forward` are PRESENT; `visibility`, `reel`, `lock` and
 * `format_strikethrough` are NOT. Anything absent must be drawn ([CurioIcon]'s
 * callers do this for B / I / U / S and the four alignments) or remapped here.
 */
private fun safeGlyphName(name: String): String = when (name) {
    // These were introduced by the social layer after the last font subset.
    // Remap to glyphs known to exist in Curio's bundled font so social icons
    // remain visible without reverting newer icon work.
    "chat_bubble" -> "notes"
    // v538 — `groups` has no glyph; `person` is THE member mark and the "You" door
    // now wears `face`, so the two doors still read apart.
    "groups" -> "person"
    "send" -> "arrow_forward"
    "more_horiz" -> "more_vert"
    "notes" -> "edit_note"
    "lock" -> "visibility_off"
    else -> name
}

@Composable
fun CurioIcon(
    name: String,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
    weight: FontWeight = FontWeight.Normal,
    // ── v530 — A SELECTED TAB MARKS ITSELF WITH A FILLED GLYPH ──────────
    //
    // The member: *"no tilt icon but instead better icon filled or something
    // indicator. not the whole blob but just the icon"*. There used to be a
    // "living" nav-icon hack here: the selected tab's glyph was scaled 1.14×
    // AND ROTATED 2.5°, which is the tilt they named. It is gone. The mark is
    // the icon now — Curio's bundled Material Symbols face is a VARIABLE font
    // (FILL 0 → 1 on its own `fvar` axes), so the selected tab draws the
    // FILLED form of the same glyph instead of wearing a blob behind it.
    filled: Boolean = false
) {
    val iconSp = (size.value / LocalDensity.current.fontScale.coerceAtLeast(1f)).sp

    var inkShiftPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .size(size)
            .semantics(mergeDescendants = true) {
                if (contentDescription != null) this.contentDescription = contentDescription
                this.role = Role.Image
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = safeGlyphName(name),
            // The FILL axis lives on the Font, never on the TextStyle — see
            // [MaterialSymbolsFilledFontFamily].
            fontFamily = if (filled) MaterialSymbolsFilledFontFamily else MaterialSymbolsFontFamily,
            fontWeight = weight,
            fontSize = iconSp,
            color = tint,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            // v532 — a `copy` of the default style, with only the two fields
            // this glyph needs. The FILL axis is NOT here: it lives on the Font
            // (see [MaterialSymbolsFilledFontFamily]), because `TextStyle` has
            // no `fontVariationSettings` field at all in Compose 1.11/1.13.
            //
            // NO FONT PADDING. Material Symbols carry extra leading above and
            // below the em box, so a glyph laid out at exactly the requested
            // size sits LOW inside it — inside a pill (whose shape clips) that
            // shaved the bottom off the icon. With the padding gone the ink
            // centring below is exact, so the ink never leaves the box the
            // caller gave it.
            style = TextStyle.Default.copy(
                lineHeight = iconSp,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            onTextLayout = { layout ->
                val inkBounds = runCatching { layout.getBoundingBox(0) }.getOrNull()
                if (inkBounds != null && layout.size.height > 0) {
                    val centred = layout.size.height / 2f -
                        (inkBounds.top + inkBounds.bottom) / 2f
                    // A glyph the font lays out oddly must not walk out of a
                    // pill's clip, so the nudge stays inside a tenth of the box.
                    val limit = layout.size.height * 0.1f
                    inkShiftPx = centred.coerceIn(-limit, limit)
                }
            },
            modifier = Modifier.offset { IntOffset(0, inkShiftPx.roundToInt()) }
        )
    }
}

@Composable
fun Modifier.curioGlyphInkNudge(yDp: Float): Modifier {
    val fontScale = LocalDensity.current.fontScale.coerceAtMost(1f)
    return this.offset(y = yDp.dp * fontScale)
}

fun SearchEngine.brandTile(): Pair<Color, String> = when (this) {
    SearchEngine.GOOGLE -> Color(0xFF4285F4) to "G"
    SearchEngine.DUCKDUCKGO -> Color(0xFFDE5833) to "D"
    SearchEngine.BING -> Color(0xFF008373) to "B"
    SearchEngine.BRAVE -> Color(0xFFFB542B) to "B"
    SearchEngine.ECOSIA -> Color(0xFF008A52) to "E"
    SearchEngine.STARTPAGE -> Color(0xFF5469EC) to "S"
    SearchEngine.YAHOO -> Color(0xFF6001D2) to "Y"
}

fun MusicService.brandTile(): Pair<Color, String> = when (this) {
    MusicService.YOUTUBE -> Color(0xFFFF0000) to CurioIcons.YouTubeActivity
    MusicService.YOUTUBE_MUSIC -> Color(0xFFFF0000) to CurioIcons.YouTubeActivity
    MusicService.APPLE_MUSIC -> Color(0xFFFA2D48) to CurioIcons.MusicNote
    MusicService.SPOTIFY -> Color(0xFF1DB954) to CurioIcons.PlayCircle
}

val MusicService.brandRes: Int
    get() = when (this) {
        MusicService.YOUTUBE -> R.drawable.ic_music_youtube
        MusicService.YOUTUBE_MUSIC -> R.drawable.ic_music_youtube_music
        MusicService.APPLE_MUSIC -> R.drawable.ic_music_apple_music
        MusicService.SPOTIFY -> R.drawable.ic_music_spotify
    }

@Composable
fun BrandMonogram(
    tileColor: Color,
    glyph: String? = null,
    letter: String? = null,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size / 3.2f))
            .background(tileColor),
        contentAlignment = Alignment.Center
    ) {
        when {
            glyph != null -> CurioIcon(
                name = glyph,
                contentDescription = null,
                tint = Color.White,
                size = size * 0.62f
            )
            letter != null -> Text(
                letter,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (size.value * 0.52f).sp,
                maxLines = 1
            )
        }
    }
}
