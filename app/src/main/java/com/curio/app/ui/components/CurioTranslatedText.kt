package com.curio.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.curio.app.data.AppPreferences
import com.curio.app.data.CurioTranslate
import com.curio.app.data.CurioTranslation
import com.curio.app.data.TranslateCheck
import com.curio.app.ui.theme.CurioDialogShape
import com.curio.app.ui.theme.curioDialogActionButtonColors
import com.curio.app.ui.theme.curioDialogContainerColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * TEXT WITH A TRANSLATE DOOR UNDER IT.
 *
 * One composable is used by posts, pull-quotes, replies and (through its own
 * bubble) direct messages, so the control, the "Translated from …" line and
 * the language-pack dialog can never read differently on two surfaces.
 *
 * The button is deliberately quiet: a small word under the body, not a filled
 * pill competing with Like and Reply. Translation is only ever started by a
 * tap — nothing is sent anywhere, because ML Kit runs on this phone.
 *
 * ── v523 — ON A POST, THE DOOR IS BEHIND A HOLD ─────────────────────────
 *
 * The member: *"the translation and auto text shows in every text in post, instead
 * show it at the flag place and hide the flag and show it only when tap and hold,
 * same for the share"*. A row of words under EVERY post made the wall read like a
 * settings screen, so on a post the door is not drawn at all: **a long press on
 * the words reveals it** ("Translated from …", See original, Language and the
 * automatic target), together with whatever else the surface keeps quiet — the
 * post's own Share (see [onHold]).
 *
 * The hold is timed on the INITIAL pass and it never consumes the press, which is
 * the difference between hiding a control and breaking the post: a tap on the
 * words still opens the post, because the card's own click never sees a consumed
 * event. The door goes away again on its own after [REVEAL_MS] (and never while
 * the language picker is open), so a post does not stay in a state the member did
 * not ask for.
 *
 * ── v528 — WHY THE HOLD IS TIMED HERE, NOT DETECTED BY THE LIBRARY ──────
 *
 * The member: *"tapping and holding the post doesnt open the dialog with options
 * to translate"*. It never could on the wall. `awaitLongPressOrCancellation`
 * listens on the MAIN pass and bails out the moment the event is CONSUMED — and
 * every post's words sit inside the card's `clickable`, whose tap detector
 * consumes the down. So the hold was cancelled by the very click it was meant to
 * live beside, on every wall card (and on the post page's own press surface),
 * while it worked in the one place no ancestor click existed.
 *
 * A long press is just "the finger stayed down for the tap timeout", so this reads
 * the INITIAL pass itself — the one pass that runs before any ancestor can consume
 * — and times the silence with `withTimeoutOrNull`. Movement past the touch slop
 * (a scroll) or a lift ends the hold without revealing anything, and the pass is
 * never consumed, so a short tap still reaches the card's click.
 *
 * @param maxLines/overflow passed through to the body so a preview keeps the
 *   shape it had before it learned to translate.
 * @param compact tighter spacing for a reply bubble.
 * @param holdToReveal true on a POST (wall, a post's page, a quote): the Translate
 *   row is hidden until the words are held. False everywhere else, so a reply and
 *   a message keep the door where it always was.
 * @param onHold fired when the hold happens, so a surface can reveal its own
 *   silently-kept actions (the post page's Share) at the same moment.
 */
/**
 * THE BODY, WITH ITS LINKS LIVE (v534).
 *
 * A link post is a note whose words contain a URL — `CommunityCardDraft` has no
 * link field, so the URL IS the content. This turns each one into a real
 * `LinkAnnotation.Url`, which `Text` opens through the platform handler, and tints
 * it with the surface's own ink colour so it reads as a link without becoming a
 * second accent in a post.
 *
 * Deliberately NOT a network lookup: no metadata, no favicon, no title fetching.
 * Linkifying is a string operation, so a wall of posts never waits on the network
 * to draw, and nothing about where a member pasted from leaves the device.
 *
 * Trailing sentence punctuation is handed back to the sentence: `see https://a.b.`
 * links `https://a.b` and keeps the full stop on the page where it belongs.
 */
private val BodyLinkRegex = Regex("""https?://[^\s]+""")

internal fun linkifiedBody(text: String, linkColor: Color): AnnotatedString {
    if (!text.contains("://")) return AnnotatedString(text)
    val styles = TextLinkStyles(
        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
    )
    return buildAnnotatedString {
        var cursor = 0
        for (match in BodyLinkRegex.findAll(text)) {
            val raw = match.value
            val url = raw.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}')
            append(text.substring(cursor, match.range.first))
            withLink(LinkAnnotation.Url(url = url, styles = styles)) { append(url) }
            append(raw.substring(url.length))
            cursor = match.range.last + 1
        }
        append(text.substring(cursor))
    }
}

@Composable
fun CurioTranslatedText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    compact: Boolean = false,
    holdToReveal: Boolean = false,
    onHold: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var target by remember { mutableStateOf(AppPreferences.getTranslationTarget(context)) }
    var showLanguages by remember { mutableStateOf(false) }
    var translation by remember(text) { mutableStateOf<CurioTranslation?>(null) }
    var showOriginal by remember(text) { mutableStateOf(false) }
    var busy by remember(text) { mutableStateOf(false) }
    var note by remember(text) { mutableStateOf<String?>(null) }
    var pendingDownload by remember(text) { mutableStateOf<TranslateCheck.Download?>(null) }
    var downloading by remember(text) { mutableStateOf(false) }
    var downloadError by remember(text) { mutableStateOf<String?>(null) }
    // v523 — whether the hidden door is showing (always, when it is not hidden).
    var revealed by remember(text, holdToReveal) { mutableStateOf(!holdToReveal) }

    // A revealed door closes itself, so a post never keeps furniture the member
    // only asked for while their thumb was down. The picker keeps it open.
    LaunchedEffect(revealed, showLanguages) {
        if (revealed && holdToReveal && !showLanguages) {
            delay(REVEAL_MS)
            revealed = false
        }
    }

    fun apply(check: TranslateCheck) {
        when (check) {
            is TranslateCheck.Ready -> scope.launch {
                busy = true
                note = null
                CurioTranslate.translate(text, check.source, check.target).fold(
                    onSuccess = { translation = it; showOriginal = false },
                    onFailure = { note = "This could not be translated." }
                )
                busy = false
            }
            is TranslateCheck.Download -> {
                downloadError = null
                pendingDownload = check
            }
            is TranslateCheck.SameLanguage -> note = "Already in ${check.label}."
            is TranslateCheck.Unsupported -> note = if (check.language.isBlank()) {
                "There is nothing to translate."
            } else {
                "This language is not available offline yet."
            }
        }
    }

    fun begin(chosen: String = target) {
        if (busy) return
        scope.launch {
            busy = true
            note = null
            val check = CurioTranslate.prepare(text, chosen.ifBlank { null })
            busy = false
            apply(check)
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
    ) {
        // v534 — THE BODY READS ITS LINKS. A link post stores its URL in the words
        // (there is no link field in the card), so without this a URL is dead grey
        // text on the wall. Every body this app draws goes through here — posts,
        // captions, replies, messages — so one annotation makes them all live.
        val shownText = translation?.takeUnless { showOriginal }?.text ?: text
        Text(
            text = remember(shownText, color) { linkifiedBody(shownText, color) },
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
            // ── THE HOLD, WITHOUT EATING THE TAP ─────────────────────
            //
            // v528 — the INITIAL pass only OBSERVES, and the hold is timed rather
            // than detected (see the note above): an ancestor's clickable consumes
            // the down on the Main pass, which is what silenced the hold before.
            modifier = if (holdToReveal) {
                Modifier.pointerInput(text) {
                    val holdMillis = viewConfiguration.longPressTimeoutMillis
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        // Null means the window elapsed with the finger still down
                        // and still: that IS the hold. A lift or a drag answers
                        // false and reveals nothing.
                        val held = withTimeoutOrNull(holdMillis) {
                            var stillDown = true
                            while (stillDown) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    stillDown = false
                                } else if ((change.position - down.position).getDistance() > slop) {
                                    stillDown = false
                                }
                            }
                            false
                        }
                        if (held == null) {
                            revealed = true
                            onHold()
                        }
                    }
                }
            } else {
                Modifier
            }
        )

        // ── v523 — NOTHING UNDER THE WORDS UNTIL THEY ARE HELD ───────
        //
        // A translation that is already on screen stays visible whatever happens:
        // hiding the words themselves behind a finger would be worse than the row
        // this change removed.
        if (!revealed && translation == null) return@Column

        if (translation != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Translated from ${translation?.sourceLabel.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.66f)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = if (showOriginal) "Show translation" else "See original",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.82f),
                    modifier = Modifier.clickable { showOriginal = !showOriginal }
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "Language",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.72f),
                    modifier = Modifier.clickable { showLanguages = true }
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = if (busy) "Translating…" else "Translate",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.72f),
                    modifier = Modifier.clickable(enabled = !busy) { begin() }
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.45f)
                )
                Text(
                    text = if (target.isBlank()) "Auto" else CurioTranslate.label(target),
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.82f),
                    modifier = Modifier.clickable(enabled = !busy) { showLanguages = true }
                )
            }
        }

        note?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                color = color.copy(alpha = 0.66f)
            )
        }
    }

    if (showLanguages) {
        CurioLanguagePickerDialog(
            selected = target,
            onPick = { code ->
                target = code
                AppPreferences.setTranslationTarget(context, code)
                showLanguages = false
                begin(code)
            },
            onDismiss = { showLanguages = false }
        )
    }

    pendingDownload?.let { download ->
        CurioTranslationDownloadDialog(
            sourceLabel = download.sourceLabel,
            targetLabel = download.targetLabel,
            downloading = downloading,
            error = downloadError,
            onDownload = {
                scope.launch {
                    downloading = true
                    downloadError = null
                    CurioTranslate.download(download.source, download.target).fold(
                        onSuccess = {
                            downloading = false
                            pendingDownload = null
                            apply(TranslateCheck.Ready(download.source, download.target))
                        },
                        onFailure = {
                            downloading = false
                            downloadError = "The language pack did not download. Check your connection and try again."
                        }
                    )
                }
            },
            onDismiss = { if (!downloading) pendingDownload = null }
        )
    }
}

/**
 * How long a revealed Translate door stays up on a post before it puts itself
 * away (v523). Long enough to read the two words and tap one, short enough that
 * a post is never left wearing controls nobody asked for.
 */
private const val REVEAL_MS = 7_000L

/**
 * THE TARGET LANGUAGE, CHOSEN ONCE (v522).
 *
 * The automatic rule (non-English to English, English to the phone's
 * language) stays the default. This list is the override: every language ML
 * Kit can translate into, searchable, plus Automatic at the top. The choice is
 * kept on the phone and used by every Translate door.
 */
@Composable
fun CurioLanguagePickerDialog(
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val all = remember { listOf("" to "Automatic") + CurioTranslate.languages() }
    val shown = remember(query, all) {
        if (query.isBlank()) all else all.filter { it.second.contains(query.trim(), true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = curioDialogContainerColor(),
        shape = CurioDialogShape,
        title = { Text("Translate to") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Automatic uses English for other languages, and your phone's language for English text.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("Search languages") },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.first.ifBlank { "auto" } }) { (code, name) ->
                        val active = if (code.isBlank()) selected.isBlank() else code == selected
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPick(code) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (active) {
                                Text(
                                    text = "Selected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                colors = curioDialogActionButtonColors(),
                onClick = onDismiss
            ) { Text("Close") }
        }
    )
}

/**
 * THE ONE-TIME LANGUAGE PACK DIALOG.
 *
 * ML Kit downloads its models on demand, so the first translate on a phone can
 * need a few dozen megabytes. This says exactly what will happen, why it is
 * worth it (offline afterwards), and which two languages the pack covers — and
 * it can be dismissed without changing anything.
 */
@Composable
fun CurioTranslationDownloadDialog(
    sourceLabel: String,
    targetLabel: String,
    downloading: Boolean,
    error: String?,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        containerColor = curioDialogContainerColor(),
        shape = CurioDialogShape,
        title = { Text("Translate $sourceLabel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Curio translates on this phone. The $sourceLabel language pack is " +
                        "a one-time download of a few dozen megabytes, then it works offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$sourceLabel → $targetLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                colors = curioDialogActionButtonColors(),
                onClick = onDownload
            ) {
                Text(if (downloading) "Downloading…" else "Download")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !downloading,
                colors = curioDialogActionButtonColors(),
                onClick = onDismiss
            ) { Text("Not now") }
        }
    )
}
